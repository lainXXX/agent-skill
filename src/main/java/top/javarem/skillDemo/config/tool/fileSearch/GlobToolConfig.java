package top.javarem.skillDemo.config.tool.fileSearch;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import top.javarem.skillDemo.config.tool.AgentTool;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;

/**
 * Glob 文件搜索工具
 * 按照 Spring AI Tool 开发规范实现
 */
@Component
@Slf4j
public class GlobToolConfig implements AgentTool {

    private static final String DEFAULT_WORKDIR = System.getProperty("user.dir");

    /**
     * 噪音目录
     */
    private static final List<String> NOISE_DIRS = List.of(
            "node_modules", ".git", "target", ".idea", "build", "dist"
    );

    /**
     * 默认最大匹配结果数
     */
    private static final int DEFAULT_MAX_RESULTS = 100;

    /**
     * 搜索文件
     *
     * @param pattern    Glob 匹配模式
     * @param maxResults 最大结果数（可选，默认 100）
     * @param context    工具上下文
     * @return 匹配的文件路径列表
     */
    @Tool(description = "递归搜索文件。支持 Glob 模式（如 **/UserService.java 查找全项目下的文件，或 src/**/*.xml 查找指定目录下的文件）。当你只知道文件名或部分路径，需要定位文件具体位置时使用。注意：该工具会自动跳过 node_modules, target 等编译目录。")
    public String searchFiles(
            @ToolParam(description = "Glob 匹配模式，例如 '**/pom.xml'、'src/main/**/*.java' 或 '**/*.json'。支持 ** 递归匹配") String pattern,

            @ToolParam(description = "最大返回结果数，防止返回过多文件路径。默认 100 个", required = false) Integer maxResults,

            ToolContext context) {

        // 1. 归一化输入：统一斜杠、剥离反引号
        String normalizedPattern = pattern.replaceAll("`", "").trim().replace("\\", "/");

        // 2. 模式校验
        if (normalizedPattern.isBlank()) {
            throw new RuntimeException(
                    "错误：Glob 匹配模式不能为空。\n" +
                    "建议：请提供有效的匹配模式，如：\n" +
                    "1. **/*.java - 查找所有 Java 文件\n" +
                    "2. src/main/**/*.java - 查找 src/main 下所有 Java 文件\n" +
                    "3. **/pom.xml - 查找项目根目录的 pom.xml"
            );
        }

        // 3. 结果数限制
        int limit = (maxResults != null && maxResults > 0) ? Math.min(maxResults, 200) : DEFAULT_MAX_RESULTS;

        // 4. 获取工作目录并解析路径
        String workDir = resolveWorkdir(context);
        Path rootPath = Paths.get(workDir);

        // 5. 路径安全校验
        if (!Files.exists(rootPath)) {
            throw new RuntimeException(
                    "错误：工作目录不存在。\n" +
                    "当前工作目录：" + workDir + "\n" +
                    "建议：请检查项目路径配置是否正确。"
            );
        }

        try {
            log.info("🤖 [Agent Action] 执行 Glob 搜索: {} | 目录: {}", normalizedPattern, workDir);

            // 6. 执行搜索
            List<String> matchedPaths = performGlobSearch(rootPath, normalizedPattern, limit);

            // 7. 结果处理
            if (matchedPaths.isEmpty()) {
                return "未找到匹配模式 '" + normalizedPattern + "' 的文件。\n" +
                        "建议：\n" +
                        "1. 检查拼写是否正确\n" +
                        "2. 尝试更宽泛的模式（如 **/*.java）\n" +
                        "3. 确认文件确实存在于项目目录中";
            }

            String result = String.join("\n", matchedPaths);
            return "找到 " + matchedPaths.size() + " 个匹配文件：\n\n" + result +
                    (matchedPaths.size() >= limit ? "\n... (结果过多，仅显示前 " + limit + " 条)" : "");

        } catch (Exception e) {
            log.error("Glob 搜索异常", e);
            throw new RuntimeException(
                    "Glob 搜索异常: " + e.getMessage() + "\n" +
                    "建议：请检查匹配模式是否正确，或尝试更简单的模式。"
            );
        }
    }

    /**
     * 执行 Glob 搜索
     */
    private List<String> performGlobSearch(Path rootPath, String pattern, int maxResults) throws IOException {
        List<String> matchedPaths = new ArrayList<>();
        PathMatcher matcher = FileSystems.getDefault().getPathMatcher("glob:" + pattern);

        Files.walkFileTree(rootPath, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                String dirName = dir.getFileName() != null ? dir.getFileName().toString() : "";
                // 噪音目录剪枝
                if (NOISE_DIRS.contains(dirName) || dirName.startsWith(".")) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                // 计算相对路径用于匹配
                Path relativePath = rootPath.relativize(file);
                // Windows 下处理路径斜杠
                String normalizedPath = relativePath.toString().replace('\\', '/');

                if (matcher.matches(relativePath) || matcher.matches(Paths.get(normalizedPath))) {
                    matchedPaths.add(normalizedPath);
                }

                // 结果数限制
                if (matchedPaths.size() >= maxResults) {
                    return FileVisitResult.TERMINATE;
                }
                return FileVisitResult.CONTINUE;
            }
        });

        return matchedPaths;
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
}
