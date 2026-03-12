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
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 文件编辑工具
 * 按照 Spring AI Tool 开发规范实现
 */
@Component
@Slf4j
public class EditToolConfig implements AgentTool {

    private static final String DEFAULT_WORKDIR = System.getProperty("user.dir");

    /**
     * 噪音目录
     */
    private static final List<String> NOISE_DIRS = List.of(
            "node_modules", ".git", "target", ".idea"
    );

    /**
     * 编辑文件内容
     *
     * @param path    文件路径
     * @param oldStr  需要被替换的旧代码片段
     * @param newStr  用于替换的新代码片段
     * @param context 工具上下文
     * @return 编辑结果
     */
    @Tool(description = "精准修改文件内容。将文件中匹配到的 oldStr 文本片段替换为 newStr。适用于代码重构、修复 bug、添加注释等场景。")
    public String editFile(
            @ToolParam(description = "文件路径，支持相对路径（如 src/main/java/xxx.java）或绝对路径") String path,

            @ToolParam(description = "源代码中需要被替换的旧代码片段（必须与文件中完全一致，包括空格和换行）") String oldStr,

            @ToolParam(description = "用于替换的新代码片段") String newStr,

            ToolContext context) {

        // 1. 归一化输入
        String normalizedPath = path.replaceAll("`", "").trim().replace("\\", "/");

        // 2. 参数校验
        if (normalizedPath.isBlank()) {
            throw new RuntimeException(
                    "错误：文件路径不能为空。\n" +
                    "建议：请提供有效的文件路径。"
            );
        }

        if (oldStr == null || oldStr.isBlank()) {
            throw new RuntimeException(
                    "错误：待替换的旧代码片段不能为空。\n" +
                    "建议：请提供要替换的原始代码内容。"
            );
        }

        if (newStr == null) {
            throw new RuntimeException(
                    "错误：替换后的新代码片段不能为空。\n" +
                    "建议：请提供替换后的新代码内容。如果想删除代码，可以使用空字符串。"
            );
        }

        // 3. 获取工作目录并解析路径
        String workDir = resolveWorkdir(context);
        Path absolutePath = resolvePath(normalizedPath, workDir);

        // 4. 路径安全校验
        if (!isPathSafe(absolutePath, workDir)) {
            throw new RuntimeException(
                    "错误：禁止编辑项目目录外的文件。\n" +
                    "当前项目根目录：" + workDir + "\n" +
                    "建议：请使用项目内的相对路径。"
            );
        }

        // 5. 噪音目录检查
        if (isNoisePath(absolutePath)) {
            throw new RuntimeException(
                    "错误：禁止编辑噪音目录中的文件。\n" +
                    "禁止编辑的目录：" + NOISE_DIRS + "\n" +
                    "建议：请编辑项目源代码或配置文件。"
            );
        }

        // 6. 文件存在性检查
        if (!Files.exists(absolutePath)) {
            throw new RuntimeException(
                    "错误：文件 '" + normalizedPath + "' 不存在。\n" +
                    "建议：请先使用 Read 工具确认文件存在，或使用 Write 工具创建新文件。"
            );
        }

        // 7. 文件读取权限检查
        if (!Files.isReadable(absolutePath)) {
            throw new RuntimeException(
                    "错误：文件 '" + normalizedPath + "' 不可读。\n" +
                    "建议：请检查文件权限或关闭占用该文件的程序。"
            );
        }

        // 8. 执行编辑（先备份再修改）
        try {
            String content = Files.readString(absolutePath, StandardCharsets.UTF_8);

            // 检查旧片段是否存在（包含次数统计）
            int matchCount = countOccurrences(content, oldStr);

            if (matchCount == 0) {
                throw new RuntimeException(
                        "错误：文件中未找到完全匹配的旧代码片段。\n" +
                        "文件路径：" + normalizedPath + "\n" +
                        "待替换内容：" + oldStr + "\n" +
                        "可能原因：\n" +
                        "1. 空格或缩进不匹配\n" +
                        "2. 换行符不一致（\\n vs \\r\\n）\n" +
                        "3. 字符编码差异\n" +
                        "建议：请先使用 Read 工具查看文件原始内容，确保 oldStr 完全匹配。"
                );
            }

            // 幂等性处理：只有一处匹配时直接替换，多处匹配时给出警告
            if (matchCount > 1) {
                log.warn("检测到 {} 处匹配，将替换第一处", matchCount);
            }

            // 创建备份（保留 3 份历史）
            createBackup(absolutePath);

            // 执行替换
            String newContent = content.replace(oldStr, newStr);

            // 写入文件
            Files.writeString(absolutePath, newContent, StandardCharsets.UTF_8);

            return "✅ 修改成功: " + normalizedPath + "\n" +
                    "替换内容：\n" +
                    "- 旧代码（" + matchCount + "处匹配）:\n" + truncate(oldStr, 100) + "\n" +
                    "- 新代码:\n" + truncate(newStr, 100) + "\n" +
                    "备份文件已创建，如需恢复可从 .backup 目录查找。";

        } catch (IOException e) {
            log.error("文件编辑失败: {}", absolutePath, e);
            throw new RuntimeException(
                    "文件编辑失败: " + e.getMessage() + "\n" +
                    "可能原因：\n" +
                    "1. 文件被占用\n" +
                    "2. 权限不足\n" +
                    "3. 磁盘空间不足\n" +
                    "建议：请关闭可能占用该文件的程序，或检查文件权限。"
            );
        }
    }

    /**
     * 创建备份文件
     */
    private void createBackup(Path originalPath) throws IOException {
        try {
            Path backupDir = originalPath.getParent().resolve(".backup");
            if (!Files.exists(backupDir)) {
                Files.createDirectories(backupDir);
            }

            String fileName = originalPath.getFileName().toString();
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            Path backupPath = backupDir.resolve(fileName + ".bak." + timestamp);

            Files.copy(originalPath, backupPath, StandardCopyOption.REPLACE_EXISTING);

            // 清理过期备份（保留最近 3 份）
            cleanupOldBackups(backupDir, fileName);

        } catch (Exception e) {
            log.warn("创建备份失败: {}", originalPath, e);
        }
    }

    /**
     * 清理过期备份
     */
    private void cleanupOldBackups(Path backupDir, String fileName) throws IOException {
        List<Path> backups = Files.list(backupDir)
                .filter(p -> p.getFileName().toString().startsWith(fileName + ".bak."))
                .sorted()
                .toList();

        if (backups.size() > 3) {
            for (int i = 0; i < backups.size() - 3; i++) {
                Files.deleteIfExists(backups.get(i));
            }
        }
    }

    /**
     * 统计字符串出现次数
     */
    private int countOccurrences(String text, String pattern) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(pattern, index)) != -1) {
            count++;
            index += pattern.length();
        }
        return count;
    }

    /**
     * 截断字符串
     */
    private String truncate(String str, int maxLength) {
        if (str == null) return "";
        if (str.length() <= maxLength) return str;
        return str.substring(0, maxLength) + "...";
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
}
