package top.javarem.skillDemo.config.tool.Bash;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import top.javarem.skillDemo.config.tool.AgentTool;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Bash 工具配置
 * 按照 Spring AI Tool 开发规范实现
 */
@Component
@Slf4j
public class BashToolConfig implements AgentTool {

    /**
     * 危险命令黑名单
     */
    private static final List<String> FORBIDDEN_COMMANDS = Arrays.asList(
            "del ", "rd ", "rmdir ", "format ", "mklink ",
            "net user", "net localgroup", "shutdown ", "reg ",
            "attrib ", "chkdsk", "diskpart", "taskkill",
            "powershell -enc", "cmd /c start"
    );

    /**
     * 需要谨慎执行的命令（需要警告）
     */
    private static final List<String> WARNING_COMMANDS = Arrays.asList(
            "rm ", "rmdir", "move ", "copy ", "xcopy",
            "icacls", "cacls"
    );

    /**
     * 噪音过滤目录
     */
    private static final List<String> NOISE_DIRS = Arrays.asList(
            "node_modules", ".git", "target", ".idea", "build", "dist"
    );

    /**
     * 默认工作目录（可通过 ToolContext 注入覆盖）
     */
    private static final String DEFAULT_WORKDIR = System.getProperty("user.dir");

    /**
     * 执行 Bash 命令
     *
     * @param command 要执行的命令
     * @param context 工具上下文（隐藏参数，用于注入安全变量）
     * @return 命令执行结果
     */
    @Tool(description = "在 Windows 终端执行构建、编译、测试等开发命令。适用于运行 Maven、Gradle、npm 等构建工具，以及执行文件系统查询命令。")
    public String executeBash(
            @ToolParam(description = "要执行的完整命令字符串（Windows CMD 语法）") String command,
            ToolContext context) {

        // 1. 归一化输入：剥离 Markdown 反引号
        String normalizedCommand = command.replaceAll("`", "").trim();

        // 2. 安全性检查：黑名单拦截
        if (isForbidden(normalizedCommand)) {
            throw new RuntimeException(
                    "错误：命令 '" + normalizedCommand + "' 包含禁止操作。\n" +
                    "禁止执行的命令包括：删除文件（del/rmdir）、格式化磁盘（format）、修改系统注册表（reg）、用户管理（net user）等。\n" +
                    "建议：如需删除文件，请提供具体文件路径而非通配符；如需执行构建，请使用 mvn/npm 等标准构建命令。"
            );
        }

        // 3. 警告性检查：提示危险操作
        if (isWarningCommand(normalizedCommand)) {
            log.warn("⚠️ 执行警告命令: {}", normalizedCommand);
        }

        // 4. 获取工作目录（支持 ToolContext 注入的安全路径）
        String workDir = resolveWorkdir(context);

        // 5. 路径校验：禁止访问沙箱外路径
        if (containsPathTraversal(normalizedCommand)) {
            throw new RuntimeException(
                    "错误：检测到路径遍历攻击尝试。\n" +
                    "建议：请使用相对路径或项目内的绝对路径，不要使用 ../../../ 等方式逃离工作目录。"
            );
        }

        // 6. 智能拦截：防止全局 tree 命令
        if (isDangerousTreeCommand(normalizedCommand)) {
            throw new RuntimeException(
                    "错误：直接运行全局 'tree' 会产生海量输出。\n" +
                    "建议：请指定具体的文件夹路径，例如 'tree /f src\\main' 或 'tree /f src\\test'。"
            );
        }

        try {
            log.info("🤖 [Tool 执行] 命令: {} | 工作目录: {}", normalizedCommand, workDir);

            // 7. 构建进程
            ProcessBuilder pb = new ProcessBuilder("cmd", "/c", normalizedCommand);
            pb.directory(new File(workDir));
            pb.redirectErrorStream(true);

            Process process = pb.start();

            // 8. 实时读取输出（防止缓冲区溢出死锁）
            StringBuilder output = new StringBuilder();
            String charsetName = System.getProperty("sun.jnu.encoding", "GBK");

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), Charset.forName(charsetName)))) {

                String line;
                int lineCount = 0;
                while ((line = reader.readLine()) != null) {
                    // 9. 噪音过滤：跳过无关目录
                    if (isNoiseLine(line)) continue;

                    output.append(line).append("\n");
                    lineCount++;

                    // 10. 严格截断：防止 Token 爆炸（约 8000 字符）
                    if (output.length() > 8000) {
                        output.append("\n[系统警告]：输出内容过长，已自动截断（前 8000 字符）。\n" +
                                "建议：请使用更精确的命令（如 grep/findstr 过滤）或指定更小的搜索范围。");
                        process.destroy();
                        break;
                    }
                }
            }

            // 11. 超时保护：30 秒强制超时
            boolean finished = process.waitFor(30, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return "执行超时：命令运行超过 30 秒，已强制终止。\n" +
                        "当前部分输出：\n" + output.toString() + "\n" +
                        "建议：请检查命令是否陷入等待输入或死循环，或使用超时参数。";
            }

            int exitCode = process.exitValue();
            String result = output.toString().trim();

            // 12. 格式化返回结果
            return formatResult(normalizedCommand, exitCode, result);

        } catch (Exception e) {
            log.error("命令执行异常: {}", normalizedCommand, e);
            throw new RuntimeException(
                    "命令执行异常: " + e.getMessage() + "\n" +
                    "建议：请检查命令语法是否正确，或确认相关命令是否已安装并配置在 PATH 中。"
            );
        }
    }

    /**
     * 解析工作目录
     * 优先从 ToolContext 获取，兜底使用默认目录
     */
    private String resolveWorkdir(ToolContext context) {
        if (context != null && context.getContext() != null) {
            Object workdir = context.getContext().get("WORKSPACE_ROOT");
            if (workdir instanceof String && Files.exists(Paths.get((String) workdir))) {
                return (String) workdir;
            }
        }
        return DEFAULT_WORKDIR;
    }

    /**
     * 检查是否包含路径遍历攻击
     */
    private boolean containsPathTraversal(String command) {
        String lower = command.toLowerCase();
        return lower.contains("..\\") || lower.contains("../") ||
               lower.contains(":\\windows\\system32") || lower.contains(":\\windows\\sys");
    }

    /**
     * 检查是否在黑名单中
     */
    private boolean isForbidden(String command) {
        String lower = command.toLowerCase();
        return FORBIDDEN_COMMANDS.stream().anyMatch(cmd -> lower.contains(cmd));
    }

    /**
     * 检查是否是警告命令
     */
    private boolean isWarningCommand(String command) {
        String lower = command.toLowerCase();
        return WARNING_COMMANDS.stream().anyMatch(cmd -> lower.contains(cmd));
    }

    /**
     * 检查是否是危险的 tree 命令
     */
    private boolean isDangerousTreeCommand(String command) {
        String trimmed = command.trim().toLowerCase();
        // 匹配 tree 但没有指定路径的情况
        return trimmed.equals("tree") ||
               (trimmed.startsWith("tree ") && !trimmed.contains("/f") && !trimmed.contains("/a"));
    }

    /**
     * 检查是否是噪音行
     */
    private boolean isNoiseLine(String line) {
        String lower = line.toLowerCase();
        return NOISE_DIRS.stream().anyMatch(dir -> lower.contains(dir + "\\") || lower.contains(dir + "/"));
    }

    /**
     * 格式化返回结果
     */
    private String formatResult(String command, int exitCode, String output) {
        String prefix = exitCode == 0 ? "✅ 执行成功" : "❌ 执行失败 (退出码: " + exitCode + ")";

        if (output.isEmpty()) {
            return prefix + " - 命令无输出";
        }

        return prefix + "\n命令: " + command + "\n输出:\n" + output;
    }
}
