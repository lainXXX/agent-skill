package top.javarem.skillDemo.config.tool.fileSearch;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import top.javarem.skillDemo.config.tool.AgentTool;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * 文件写入工具
 * 按照 Spring AI Tool 开发规范实现
 */
@Component
@Slf4j
public class WriteToolConfig implements AgentTool {

    private static final String DEFAULT_WORKDIR = System.getProperty("user.dir");

    /**
     * 最大单次写入大小（1MB）
     */
    private static final long MAX_FILE_SIZE = 1024 * 1024;

    /**
     * 禁止写入的文件类型
     */
    private static final List<String> FORBIDDEN_EXTENSIONS = List.of(
            ".exe", ".dll", ".so", ".class", ".jar", ".war"
    );

    /**
     * 噪音目录
     */
    private static final List<String> NOISE_DIRS = List.of(
            "node_modules", ".git", "target", ".idea"
    );

    /**
     * 写入文件内容
     *
     * @param path    文件路径
     * @param content 文件内容
     * @param context 工具上下文
     * @return 写入结果
     */
    @Tool(description = "将文本内容写入到指定文件。如果文件不存在会自动创建。支持自动创建父目录。适用于创建新文件或覆盖现有文件内容。")
    public String writeFile(
            @ToolParam(description = "文件路径，支持相对路径（如 src/main/java/xxx.java）或绝对路径") String path,

            @ToolParam(description = "要写入的文件完整内容") String content,

            ToolContext context) {
        log.info(".writeFile: {}", path);
        // 1. 归一化输入
        String normalizedPath = path.replaceAll("`", "").trim().replace("\\", "/");

        // 2. 路径校验
        if (normalizedPath.isBlank()) {
            throw new RuntimeException(
                    "错误：文件路径不能为空。\n" +
                    "建议：请提供有效的文件路径。"
            );
        }

        // 3. 内容校验
        if (content == null) {
            throw new RuntimeException(
                    "错误：文件内容不能为空。\n" +
                    "建议：请提供要写入的内容。"
            );
        }

        // 4. 内容大小校验
        if (content.getBytes(StandardCharsets.UTF_8).length > MAX_FILE_SIZE) {
            throw new RuntimeException(
                    "错误：文件内容过大（超过 1MB）。\n" +
                    "建议：请分批写入大文件内容，或减少单次写入的数据量。"
            );
        }

        // 5. 获取工作目录并解析路径
        String workDir = resolveWorkdir(context);
        Path absolutePath = resolvePath(normalizedPath, workDir);

        // 6. 路径安全校验
        if (!isPathSafe(absolutePath, workDir)) {
            throw new RuntimeException(
                    "错误：禁止写入项目目录外的路径。\n" +
                    "当前项目根目录：" + workDir + "\n" +
                    "建议：请使用项目内的相对路径。"
            );
        }

        // 7. 噪音目录检查
        if (isNoisePath(absolutePath)) {
            throw new RuntimeException(
                    "错误：禁止写入噪音目录中的文件。\n" +
                    "禁止写入的目录：" + NOISE_DIRS + "\n" +
                    "建议：请将文件写入项目源代码或配置文件目录。"
            );
        }

        // 8. 文件类型检查
        if (isForbiddenFileType(absolutePath)) {
            throw new RuntimeException(
                    "错误：禁止写入可执行文件或编译产物。\n" +
                    "禁止的文件类型：" + FORBIDDEN_EXTENSIONS + "\n" +
                    "建议：请写入源代码或配置文件。"
            );
        }

        // 9. 执行写入
        try {
            // 自动创建父目录
            Path parentDir = absolutePath.getParent();
            if (parentDir != null && !Files.exists(parentDir)) {
                Files.createDirectories(parentDir);
            }

            // 幂等性检查：文件已存在
            if (Files.exists(absolutePath)) {
                log.info("文件已存在，将被覆盖: {}", absolutePath);
            }

            // 写入文件
            Files.writeString(absolutePath, content, StandardCharsets.UTF_8);

            return "✅ 文件写入成功: " + normalizedPath + "\n" +
                    "文件大小: " + content.getBytes(StandardCharsets.UTF_8).length + " bytes\n" +
                    "如需修改文件内容，请使用 Edit 工具进行精准修改。";

        } catch (Exception e) {
            log.error("文件写入失败: {}", absolutePath, e);
            throw new RuntimeException(
                    "文件写入失败: " + e.getMessage() + "\n" +
                    "可能原因：\n" +
                    "1. 磁盘空间不足\n" +
                    "2. 文件被占用\n" +
                    "3. 权限不足\n" +
                    "建议：请检查磁盘空间或关闭占用该文件的程序。"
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
     * 检查是否是噪音路径
     */
    private boolean isNoisePath(Path path) {
        String pathStr = path.toString().toLowerCase();
        return NOISE_DIRS.stream().anyMatch(dir ->
                pathStr.contains("/" + dir + "/") || pathStr.contains("\\" + dir + "\\")
        );
    }

    /**
     * 检查是否是禁止的文件类型
     */
    private boolean isForbiddenFileType(Path path) {
        String fileName = path.getFileName() != null ? path.getFileName().toString().toLowerCase() : "";
        return FORBIDDEN_EXTENSIONS.stream().anyMatch(fileName::endsWith);
    }
}
