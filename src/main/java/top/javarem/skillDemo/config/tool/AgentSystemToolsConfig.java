package top.javarem.skillDemo.config.tool;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Description;
import org.springframework.ai.tool.annotation.ToolParam;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

@Configuration
@Slf4j
public class AgentSystemToolsConfig {
    // 1.1 定义输入参数的 Schema（使用 @ToolParam 让大模型知道怎么传参）
    public record ReadRequest(
        @ToolParam(description = "要读取的文件路径，例如 references/schema.md， 如果没有匹配的 返回 \"NONE\"") String filePath
    ) {}


    // 1.2 注册工具 Bean，Bean 的名称 "Read" 就是大模型看到的工具名称
    @Bean("Read")
    @Description("读取本地文件的详细内容。当需要查阅参考文档或示例文件时调用。")
    public Function<ReadRequest, String> readTool() {
        return request -> {
            try {
                if (request.filePath().equals("NONE")) return "不需要读取文件";
                System.out.println("🤖 [Tool 执行] 正在读取文件: " + request.filePath());
                Path path = Paths.get(request.filePath());
                String s = Files.readString(path);
                System.out.println("文件内容: " + s);
                return s; // 实际生产中建议加上最大读取长度限制
            } catch (Exception e) {
                return "文件读取失败: " + e.getMessage();
            }
        };
    }

    // ==========================================
    // 2. 定义 Bash (脚本执行) 工具
    // ==========================================

    /**
     * 定义请求对象
     */
    public record BashRequest(
            @ToolParam(description = "要在终端执行的完整命令字符串（Windows CMD 语法）") String command
    ) {}

    @Bean("Bash")
    @Description("在 Windows 终端执行安全指令。具备噪音过滤和长输出截断功能，防止上下文爆炸。")
    public Function<BashRequest, String> bashTool() {
        return request -> {
            String cmd = request.command();

            // 1. 安全检查：拦截危险命令
            if (isDangerous(cmd)) {
                return "拒绝执行：检测到潜在的危险操作（如删除、系统修改等）。本工具仅允许查询和基础脚本运行。";
            }

            // 2. 噪音策略：优化 tree/dir 命令
            if (cmd.contains("tree") && !cmd.contains("target") && cmd.length() < 15) {
                return "执行被拦截：直接运行全局 'tree' 会产生海量输出。请指定具体的文件夹路径，例如 'tree /f src'。";
            }

            try {
                log.info("🤖 [Tool 执行] 正在运行命令: {}", cmd);

                // 3. 构建进程
                ProcessBuilder pb = new ProcessBuilder("cmd", "/c", cmd);
                pb.directory(new File(System.getProperty("user.dir")));
                pb.redirectErrorStream(true); // 合并错误流

                Process process = pb.start();

                // 4. 实时读取输出（防止缓冲区溢出死锁）
                StringBuilder output = new StringBuilder();
                // Windows CMD 通常使用 GBK (System.getProperty("sun.jnu.encoding") 亦可)
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(process.getInputStream(), Charset.forName("GBK")))) {

                    String line;
                    int lineCount = 0;
                    while ((line = reader.readLine()) != null) {
                        // 智能过滤：跳过常见的干扰目录（虽然 tree 不原生支持，但我们在 Java 层过滤输出）
                        if (isNoiseLine(line)) continue;

                        output.append(line).append("\n");
                        lineCount++;

                        // 5. 严格截断：防止 Token 爆炸 (限制为约 8000 字符)
                        if (output.length() > 8000) {
                            output.append("\n[系统警告]：输出内容过长，已自动截断。建议使用更精确的命令或配合 findstr 过滤。");
                            process.destroy(); // 强行终止子进程
                            break;
                        }
                    }
                }

                // 6. 超时保护：设定 15 秒强制超时
                boolean finished = process.waitFor(15, TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    return "执行超时：命令运行超过 15 秒，已强制终止。当前部分输出：\n" + output.toString();
                }

                String finalResult = output.toString().trim();
                return finalResult.isEmpty() ? "命令执行成功，但无控制台输出。" : finalResult;

            } catch (Exception e) {
                log.error("命令执行异常", e);
                return "命令执行异常: " + e.getMessage();
            }
        };
    }

    /**
     * 安全审计：黑名单机制
     */
    private boolean isDangerous(String cmd) {
        String c = cmd.toLowerCase();
        List<String> blackList = Arrays.asList(
                "del ", "rd ", "rmdir ", "format ", "mklink ",
                "net user", "net localgroup", "shutdown ", "reg ",
                "attrib ", "chkdsk", "diskpart"
        );
        return blackList.stream().anyMatch(c::contains);
    }

    /**
     * 噪音过滤：移除输出中的垃圾信息
     */
    private boolean isNoiseLine(String line) {
        String l = line.toLowerCase();
        // 过滤 node_modules, .git, target 等目录的展开内容
        return l.contains("node_modules") ||
                l.contains(".git\\") ||
                l.contains("target\\") ||
                l.contains(".idea\\");
    }

    public record WriteRequest(
            @ToolParam(description = "文件绝对路径") String path,
            @ToolParam(description = "文件完整内容") String content
    ) {}

    @Bean("Write") // 注册为 "Write" 工具
    @Description("将文本内容写入到指定文件。如果文件不存在会自动创建。")
    public Function<WriteRequest, String> writeTool() {
        return request -> {
            try {
                Path p = Paths.get(request.path());
                // 自动创建父目录
                if (p.getParent() != null) Files.createDirectories(p.getParent());
                // 写入文件
                Files.writeString(p, request.content(), StandardCharsets.UTF_8);
                return "✅ 文件写入成功: " + request.path();
            } catch (Exception e) {
                return "❌ 写入失败: " + e.getMessage();
            }
        };
    }


    public record GrepRequest(
            @ToolParam(description = "要搜索的关键词或代码片段（区分大小写）") String query,
            @ToolParam(description = "搜索的相对目录路径，如 'src/main' 或 '.'") String path
    ) {}

    @Bean("Grep")
    @Description("在指定目录下全局搜索包含特定关键词的文件和行号。当不知道具体修改哪个文件时使用。")
    public Function<GrepRequest, String> grepTool() {
        return request -> {
            System.out.println("🤖 [Tool 执行] 正在搜索目录 '" + request.path() + "' 中的关键字: " + request.query());

            // 规范化路径：统一将 / 替换为系统路径分隔符
            String normalizedPath = request.path().replace('/', File.separatorChar).replace('\\', File.separatorChar);
            Path startPath;

            // 如果是绝对路径直接使用，否则拼接 user.dir
            if (Paths.get(normalizedPath).isAbsolute()) {
                startPath = Paths.get(normalizedPath);
            } else {
                startPath = Paths.get(System.getProperty("user.dir"), normalizedPath);
            }

            if (!Files.exists(startPath)) {
                return "❌ 搜索失败: 目录 " + request.path() + " 不存在。";
            }

            List<String> results = new ArrayList<>();
            int maxResults = 100; // 限制返回数量，防止 Token 爆炸

            try {
                Files.walkFileTree(startPath, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                        // 跳过常见的二进制文件和隐藏目录
                        String fileName = file.toString().toLowerCase();
                        if (fileName.contains("/.git/") || fileName.contains("\\.git\\") ||
                                fileName.endsWith(".class") || fileName.endsWith(".jar") || fileName.endsWith(".png")) {
                            return FileVisitResult.CONTINUE;
                        }

                        try {
                            List<String> lines = Files.readAllLines(file);
                            for (int i = 0; i < lines.size(); i++) {
                                if (lines.get(i).contains(request.query())) {
                                    // 记录相对路径、行号和具体内容，使用 / 作为统一分隔符输出
                                    String relativePath = startPath.relativize(file).toString()
                                            .replace('\\', '/');
                                    results.add(relativePath + ":" + (i + 1) + ": " + lines.get(i).trim());
                                    if (results.size() >= maxResults) {
                                        return FileVisitResult.TERMINATE; // 达到上限提前结束
                                    }
                                }
                            }
                        } catch (Exception ignored) {
                            // 忽略无法读取的文件
                        }
                        return FileVisitResult.CONTINUE;
                    }
                });

                if (results.isEmpty()) {
                    return "未找到包含 '" + request.query() + "' 的结果。";
                }
                return String.join("\n", results) +
                        (results.size() >= maxResults ? "\n... (结果已截断，仅显示前 " + maxResults + " 条)" : "");

            } catch (Exception e) {
                return "❌ 搜索过程发生异常: " + e.getMessage();
            }
        };
    }

    public record ReplaceRequest(
            @ToolParam(description = "文件相对路径") String path,
            @ToolParam(description = "源代码中需要被替换的旧代码片段（必须与文件中完全一致）") String oldStr,
            @ToolParam(description = "用于替换的新代码片段") String newStr
    ) {}

    @Bean("Edit")
    @Description("精准修改文件内容。将文件中匹配到的 oldStr 文本片段替换为 newStr。保持文件其他部分不变。")
    public Function<ReplaceRequest, String> editTool() {
        return request -> {
            System.out.println("🤖 [Tool 执行] 正在修改文件: " + request.path());
            Path filePath = Paths.get(System.getProperty("user.dir"), request.path());

            if (!Files.exists(filePath)) {
                return "❌ 修改失败: 文件 " + request.path() + " 不存在。请先使用 Read 或 Grep 工具确认路径。";
            }

            try {
                String content = Files.readString(filePath);

                // 检查旧片段是否存在
                if (!content.contains(request.oldStr())) {
                    return "❌ 修改失败: 文件中未找到完全匹配的 oldStr 片段。请检查空格、换行符是否一致，建议先使用 Read 工具查看原始内容。";
                }

                // 执行替换（这里使用 replace 而不是 replaceAll，避免正则转义问题，且会替换所有匹配项）
                String newContent = content.replace(request.oldStr(), request.newStr());

                // 写回文件
                Files.writeString(filePath, newContent);
                return "✅ 修改成功: 文件 " + request.path() + " 已更新。";

            } catch (Exception e) {
                return "❌ 修改文件时发生异常: " + e.getMessage();
            }
        };
    }

        public record AskUserRequest(
                @ToolParam(description = "你想向用户提出的具体问题或需要确认的事项") String question
        ) {}

        @Bean("AskUser")
        @Description("当信息不足、需要确认高风险操作或需要用户提供密码时，调用此工具向人类提问。")
        public Function<AskUserRequest, String> askUserTool() {
            return request -> {
                // 1. 打印提示信息
                System.out.println("\n==================================================");
                System.out.println("🔔 [Agent 中断] 大模型遇到问题，需要人类协助:");
                System.out.println("❓ 问题: " + request.question());
                System.out.println("==================================================");

                // 2. 尝试获取交互式控制台
                Console console = System.console();
                if (console != null) {
                    // 有控制台环境，使用 Console API（非阻塞）
                    String answer = new String(console.readPassword("👉 请输入你的回答 (按回车提交): "));
                    System.out.println("✅ 已收到回答，Agent 将继续工作...\n");
                    return "人类用户的回答是: " + answer;
                }

                // 3. 无控制台环境（IDE 或非交互式），使用超时检测
                System.out.println("⚠️ 检测到非交互式环境，尝试读取用户输入...");
                System.out.print("👉 请输入你的回答 (按回车提交): ");
                System.out.flush();

                try {
                    // 使用带超时的非阻塞读取
                    String answer = readLineWithTimeout(30); // 30秒超时
                    if (answer != null) {
                        System.out.println("✅ 已收到回答，Agent 将继续工作...\n");
                        return "人类用户的回答是: " + answer;
                    } else {
                        return "⏱️ 等待用户输入超时（30秒），请重新运行并确保在交互式终端中执行。";
                    }
                } catch (Exception e) {
                    return "❌ 获取用户输入失败: " + e.getMessage();
                }
            };
        }

        /**
         * 带超时的行读取（兼容非交互式环境）
         */
        private String readLineWithTimeout(int timeoutSeconds) throws Exception {
            Thread inputReader = new Thread(() -> {
                try {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
                    String line = reader.readLine();
                    synchronized (this) {
                        pendingInput = line;
                        this.notifyAll();
                    }
                } catch (IOException e) {
                    // 忽略
                }
            });

            inputReader.setDaemon(true);
            inputReader.start();

            synchronized (this) {
                this.wait(timeoutSeconds * 1000L);
                return pendingInput;
            }
        }

        private volatile String pendingInput;
}