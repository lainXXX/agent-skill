package top.javarem.skillDemo.config.tool.fileSearch;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import top.javarem.skillDemo.config.tool.AgentTool;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 全局文本搜索工具
 * 按照 Spring AI Tool 开发规范实现
 */
@Component
@Slf4j
public class GrepToolConfig implements AgentTool {

    private static final String DEFAULT_WORKDIR = System.getProperty("user.dir");

    /**
     * 默认最大搜索结果数
     */
    private static final int DEFAULT_MAX_RESULTS = 50;

    /**
     * 噪音目录
     */
    private static final List<String> NOISE_DIRS = List.of(
            "node_modules", ".git", "target", ".idea", "build", "dist"
    );

    /**
     * 二进制文件扩展名
     */
    private static final List<String> BINARY_EXTENSIONS = List.of(
            ".jar", ".class", ".exe", ".png", ".jpg", ".jpeg", ".pdf", ".zip", ".tar", ".gz"
    );

    /**
     * 搜索文件内容
     *
     * @param query     搜索关键词
     * @param path      搜索路径（可选，默认当前目录）
     * @param maxResults 最大结果数（可选，默认 50）
     * @param context  工具上下文
     * @return 搜索结果
     */
    @Tool(description = "全局文本检索工具。当你需要跨文件查找特定变量引用、定位报错堆栈提到的代码行、或搜索功能实现逻辑时调用。返回包含关键词的文件路径、行号及上下文。")
    public String grep(
            @ToolParam(description = "要搜索的关键词或代码片段（区分大小写）。请勿包含 Markdown 反引号") String query,

            @ToolParam(description = "搜索的相对目录路径，如 'src/main' 或 '.'。默认当前目录", required = false) String path,

            @ToolParam(description = "最大返回结果数，防止返回过多内容。默认 50 条", required = false) Integer maxResults,

            ToolContext context) {

        // 1. 归一化输入
        String normalizedQuery = query.replaceAll("`", "").trim();
        String normalizedPath = (path == null || path.isBlank()) ? "." : path.replace("\\", "/");
        int limit = (maxResults != null && maxResults > 0) ? Math.min(maxResults, 200) : DEFAULT_MAX_RESULTS;

        // 2. 查询词校验
        if (normalizedQuery.isBlank()) {
            throw new RuntimeException(
                    "错误：搜索关键词不能为空。\n" +
                    "建议：请提供有效的搜索关键词，如变量名、函数名或代码片段。"
            );
        }

        // 3. 获取工作目录并解析路径
        String workDir = resolveWorkdir(context);
        Path startPath = resolvePath(normalizedPath, workDir);

        // 4. 路径安全校验
        if (!isPathSafe(startPath, workDir)) {
            throw new RuntimeException(
                    "错误：禁止搜索项目目录外的路径。\n" +
                    "当前项目根目录：" + workDir + "\n" +
                    "建议：请使用项目内的相对路径进行搜索。"
            );
        }

        // 5. 路径存在性检查
        if (!Files.exists(startPath)) {
            throw new RuntimeException(
                    "错误：搜索路径 '" + normalizedPath + "' 不存在。\n" +
                    "建议：请检查路径拼写是否正确，或使用 Glob 工具确认目录结构。"
            );
        }

        // 6. 执行搜索
        try {
            List<String> results = performSearch(startPath, normalizedQuery, limit);

            if (results.isEmpty()) {
                return "未找到包含关键词 '" + normalizedQuery + "' 的文本。\n" +
                        "建议：\n" +
                        "1. 检查关键词大小写是否正确\n" +
                        "2. 尝试使用更通用的关键词\n" +
                        "3. 确认搜索路径是否正确";
            }

            return String.join("\n", results) +
                    (results.size() >= limit ? "\n... (已显示前 " + limit + " 条，搜索结果可能更多，请缩小搜索范围)" : "");

        } catch (Exception e) {
            log.error("搜索异常: {}", startPath, e);
            throw new RuntimeException(
                    "搜索异常: " + e.getMessage() + "\n" +
                    "建议：请检查搜索路径是否正确，或尝试指定更具体的目录。"
            );
        }
    }

    /**
     * 执行搜索
     */
    private List<String> performSearch(Path startPath, String query, int maxResults) throws IOException {
        List<String> results = new ArrayList<>();

        Files.walkFileTree(startPath, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                String dirName = dir.getFileName() != null ? dir.getFileName().toString() : "";
                if (NOISE_DIRS.contains(dirName) || dirName.startsWith(".")) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                // 跳过超大文件和二进制文件
                if (attrs.size() > 500_000) return FileVisitResult.CONTINUE;
                if (isBinaryFile(file)) return FileVisitResult.CONTINUE;

                try (java.util.stream.Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
                    final int[] lineNum = {1};
                    lines.forEach(line -> {
                        if (results.size() < maxResults && line.contains(query)) {
                            try {
                                String rel = startPath.relativize(file).toString().replace('\\', '/');
                                results.add(String.format("%s:%d: %s", rel, lineNum[0], line.trim()));
                            } catch (Exception ignored) {}
                        }
                        lineNum[0]++;
                    });
                } catch (Exception ignored) {}

                return results.size() >= maxResults ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
            }
        });

        return results;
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
     * 解析绝对路径
     */
    private Path resolvePath(String relativeOrAbsolutePath, String workDir) {
        Path path = Paths.get(relativeOrAbsolutePath);
        if (path.isAbsolute()) {
            return path;
        }
        return Paths.get(workDir, relativeOrAbsolutePath);
    }

    /**
     * 校验路径安全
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
     * 判断是否是二进制文件
     */
    private boolean isBinaryFile(Path file) {
        String fileName = file.getFileName() != null ? file.getFileName().toString().toLowerCase() : "";
        return BINARY_EXTENSIONS.stream().anyMatch(fileName::endsWith);
    }
}
