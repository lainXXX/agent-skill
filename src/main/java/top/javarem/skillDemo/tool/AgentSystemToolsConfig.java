package top.javarem.skillDemo.tool;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Description;
import org.springframework.ai.tool.annotation.ToolParam;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

@Configuration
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
    
    public record BashRequest(
        @ToolParam(description = "需要执行的终端命令，例如 python scripts/gen.py --rows 10") String command
    ) {}

    @Bean("Bash")
    @Description("在终端执行 Windows CMD 或 Python 脚本指令。仅返回控制台输出结果，不会读取脚本源码。")
    public Function<BashRequest, String> bashTool() {
        return request -> {
            try {
                System.out.println("🤖 [Tool 执行] 正在运行命令: " + request.command());
                Process process = new ProcessBuilder("cmd", "/c", request.command())
                        .directory(new java.io.File(System.getProperty("user.dir")))
                        .start();
                
                // 等待执行完毕并获取输出（Windows CMD 使用 GBK 编码）
                process.waitFor();
                String output = new String(process.getInputStream().readAllBytes(), "GBK");
                String error = new String(process.getErrorStream().readAllBytes(), "GBK");

                return output.isEmpty() ? error : output;
            } catch (Exception e) {
                return "命令执行异常: " + e.getMessage();
            }
        };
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