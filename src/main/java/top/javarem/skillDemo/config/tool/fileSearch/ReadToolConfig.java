package top.javarem.skillDemo.config.tool.fileSearch;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import top.javarem.skillDemo.config.tool.AgentTool;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 文件读取工具
 * 按照 Spring AI Tool 开发规范实现
 */
@Component
@Slf4j
public class ReadToolConfig implements AgentTool {

    /**
     * 默认工作目录
     */
    private static final String DEFAULT_WORKDIR = System.getProperty("user.dir");

    /**
     * 默认最大读取行数（防止 Token 爆炸）
     */
    private static final int DEFAULT_MAX_LINES = 500;

    /**
     * 最大单文件大小（10MB）
     */
    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024;

    /**
     * 噪音过滤目录
     */
    private static final List<String> NOISE_DIRS = List.of(
            "node_modules", ".git", "target", ".idea", "build", "dist"
    );

    /**
     * 读取文件内容
     *
     * @param filePath  文件路径
     * @param maxLines 最大读取行数（可选，默认 500）
     * @param context  工具上下文（隐藏参数）
     * @return 文件内容
     */
    @Tool(description = "读取指定文件的内容。当需要查看源代码、配置文件、文档等文件内容时调用此工具。支持指定读取行数范围。")
    public String readFile(
            @ToolParam(description = "要读取的文件路径，支持相对路径（如 src/main/java/xxx.java）或绝对路径") String filePath,

            @ToolParam(description = "最大读取行数，防止返回过多内容导致 Token 溢出。默认 500 行", required = false) Integer maxLines,

            ToolContext context) {
        log.info("开始执行阅读文件，文件路径: {}", filePath);
        // 1. 归一化输入：剥离 Markdown 反引号
        String normalizedPath = filePath.replaceAll("`", "").trim();

        // 2. 容错处理：处理 "NONE" 等特殊值
        if (normalizedPath.equalsIgnoreCase("NONE")) {
            return "用户表示不需要读取文件";
        }

        // 3. 路径归一化：统一斜杠方向
        normalizedPath = normalizedPath.replace("\\", "/");

        // 4. 获取工作目录并解析绝对路径
        String workDir = resolveWorkdir(context);
        Path absolutePath = resolvePath(normalizedPath, workDir);

        // 5. 路径安全校验：禁止访问沙箱外路径
        if (!isPathSafe(absolutePath, workDir)) {
            throw new RuntimeException(
                    "错误：禁止访问项目目录外的文件。\n" +
                    "当前项目根目录：" + workDir + "\n" +
                    "建议：请使用项目内的相对路径，或检查是否误用了绝对路径。"
            );
        }

        // 6. 噪音目录过滤：跳过 node_modules 等
        if (isNoisePath(absolutePath)) {
            throw new RuntimeException(
                    "错误：尝试读取噪音目录中的文件。\n" +
                    "禁止读取的目录：" + NOISE_DIRS + "\n" +
                    "建议：请读取项目源代码或配置文件，不要读取构建产物目录。"
            );
        }

        // 7. 文件存在性检查
        if (!Files.exists(absolutePath)) {
            // 提供当前目录的文件列表作为参考
            String fileList = listNearbyFiles(absolutePath.getParent());
            throw new RuntimeException(
                    "错误：未找到文件 '" + normalizedPath + "'。\n" +
                    "可能原因：文件不存在或路径拼写错误。\n" +
                    (fileList.isEmpty() ? "" : "当前目录文件列表：" + fileList + "\n") +
                    "建议：请使用 Glob 工具搜索文件，或检查路径拼写是否正确。"
            );
        }

        // 8. 文件大小检查
        try {
            long fileSize = Files.size(absolutePath);
            if (fileSize > MAX_FILE_SIZE) {
                throw new RuntimeException(
                        "错误：文件过大（" + formatFileSize(fileSize) + "），超过最大限制（10MB）。\n" +
                        "建议：请分批读取大文件，或使用 grep 工具搜索特定内容。"
                );
            }
        } catch (IOException e) {
            log.warn("获取文件大小失败: {}", absolutePath, e);
        }

        // 9. 读取权限检查
        if (!Files.isReadable(absolutePath)) {
            throw new RuntimeException(
                    "错误：文件 '" + normalizedPath + "' 不可读。\n" +
                    "可能原因：文件被占用或没有读取权限。\n" +
                    "建议：请关闭可能占用该文件的程序，或检查文件权限设置。"
            );
        }

        // 10. 读取文件内容（带行数限制）
        int limit = (maxLines != null && maxLines > 0) ? Math.min(maxLines, 2000) : DEFAULT_MAX_LINES;

        try {
            List<String> allLines = Files.readAllLines(absolutePath, StandardCharsets.UTF_8);
            int totalLines = allLines.size();

            if (totalLines <= limit) {
                // 文件内容较少，直接返回全部
                return String.join("\n", allLines);
            } else {
                // 文件内容较多，截断并返回摘要
                List<String> partialLines = allLines.subList(0, limit);
                return String.join("\n", partialLines) +
                        "\n\n[文件截断] 文件共 " + totalLines + " 行，已显示前 " + limit + " 行。" +
                        "如需查看更多内容，请重新调用并指定 maxLines 参数。";
            }

        } catch (IOException e) {
            log.error("文件读取失败: {}", absolutePath, e);
            throw new RuntimeException(
                    "文件读取失败: " + e.getMessage() + "\n" +
                    "建议：请检查文件编码是否为 UTF-8，或文件是否已损坏。"
            );
        }
    }

    /**
     * 解析工作目录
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
     * 解析文件绝对路径
     */
    private Path resolvePath(String relativeOrAbsolutePath, String workDir) {
        Path path = Paths.get(relativeOrAbsolutePath);
        if (path.isAbsolute()) {
            return path;
        }
        return Paths.get(workDir, relativeOrAbsolutePath);
    }

    /**
     * 校验路径是否在沙箱内
     */
    private boolean isPathSafe(Path path, String workDir) {
        try {
            Path normalizedPath = path.toAbsolutePath().normalize();
            Path normalizedWorkDir = Paths.get(workDir).toAbsolutePath().normalize();
            return normalizedPath.startsWith(normalizedWorkDir);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 检查是否是噪音路径
     */
    private boolean isNoisePath(Path path) {
        String pathStr = path.toString().toLowerCase();
        return NOISE_DIRS.stream().anyMatch(dir ->
                pathStr.contains("/" + dir.toLowerCase() + "/") ||
                pathStr.contains("\\" + dir.toLowerCase() + "\\")
        );
    }

    /**
     * 列出附近文件
     */
    private String listNearbyFiles(Path parentDir) {
        if (parentDir == null || !Files.isDirectory(parentDir)) {
            return "";
        }
        try {
            return Files.list(parentDir)
                    .filter(p -> !p.getFileName().toString().startsWith("."))
                    .limit(20)
                    .map(p -> p.getFileName().toString())
                    .collect(Collectors.joining(", "));
        } catch (IOException e) {
            return "";
        }
    }

    /**
     * 格式化文件大小
     */
    private String formatFileSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.2f KB", bytes / 1024.0);
        return String.format("%.2f MB", bytes / (1024.0 * 1024.0));
    }
}
