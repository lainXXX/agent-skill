package top.javarem.skillDemo.config.tool;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

/**
 * Task 并行子任务发起工具
 * 主 Agent 将复杂任务拆解，派发给子 Agent 独立运行
 * 适合大规模代码重构或分析
 */
@Component
@Slf4j
public class TaskToolConfig implements AgentTool {

    /**
     * 子任务超时时间（秒）
     */
    private static final int SUBTASK_TIMEOUT_SECONDS = 300;

    /**
     * 最大并发子任务数
     */
    private static final int MAX_CONCURRENT_TASKS = 5;

    /**
     * 线程池
     */
    private final ExecutorService executorService;

    public TaskToolConfig() {
        this.executorService = Executors.newFixedThreadPool(MAX_CONCURRENT_TASKS);
    }

    /**
     * 发起子任务
     *
     * @param taskPrompt    子任务的清晰描述
     * @param contextFiles 需要带入子任务的文件路径列表（可选）
     * @return 子任务执行结果
     */
    @Tool(name = "task", description = "发起子任务。适用：复杂任务拆解/大规模重构/并行分析。返回：Markdown摘要")
    public String task(
            @ToolParam(description = "任务描述。包含目标/要求/输出格式") String taskPrompt,
            @ToolParam(description = "上下文文件路径。可选", required = false) List<String> contextFiles) {
        log.info("收到子任务请求: {}", taskPrompt);
        // 1. 参数校验
        if (taskPrompt == null || taskPrompt.trim().isEmpty()) {
            return buildErrorResponse("子任务描述不能为空", "请提供清晰的子任务描述");
        }

        String normalizedTask = taskPrompt.trim();

        // 2. 读取上下文文件内容
        String contextContent = "";
        if (contextFiles != null && !contextFiles.isEmpty()) {
            contextContent = loadContextFiles(contextFiles);
        }

        // 3. 准备子任务
        String fullTask = buildFullTask(normalizedTask, contextContent);

        // 4. 模拟子任务执行（实际应该启动新的 Agent）
        // 这里提供一个框架，实际实现需要根据具体 Agent 框架来定制
        try {
            SubTaskResult result = executeSubTask(fullTask);

            if (result.success) {
                return buildSuccessResponse(normalizedTask, result);
            } else {
                return buildFailureResponse(normalizedTask, result);
            }

        } catch (Exception e) {
            log.error("子任务执行失败", e);
            return buildErrorResponse("子任务执行失败: " + e.getMessage(),
                    "请检查任务描述是否清晰合理");
        }
    }

    /**
     * 批量发起多个子任务（并行）
     *
     * @param tasks 多个子任务的描述列表
     * @return 所有子任务的执行结果
     */
    @Tool(name = "task_batch", description = "批量发起并行子任务。适用：同时处理多个独立任务")
    public String taskBatch(
            @ToolParam(description = "任务描述列表。各任务应独立可执行") List<String> tasks) {

        // 1. 参数校验
        if (tasks == null || tasks.isEmpty()) {
            return buildErrorResponse("任务列表不能为空", "请提供至少一个子任务");
        }

        if (tasks.size() > MAX_CONCURRENT_TASKS) {
            return buildErrorResponse("任务数量超出限制",
                    "最多允许 " + MAX_CONCURRENT_TASKS + " 个并行任务");
        }

        // 2. 并行执行所有子任务
        try {
            List<Future<SubTaskResult>> futures = new ArrayList<>();

            for (String task : tasks) {
                Future<SubTaskResult> future = executorService.submit(() -> executeSubTask(task));
                futures.add(future);
            }

            // 3. 收集结果
            List<SubTaskResult> results = new ArrayList<>();
            for (int i = 0; i < futures.size(); i++) {
                try {
                    SubTaskResult result = futures.get(i).get(SUBTASK_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                    results.add(result);
                } catch (TimeoutException e) {
                    results.add(new SubTaskResult(false, "任务执行超时", "任务 #" + (i + 1) + " 超时未完成"));
                } catch (ExecutionException e) {
                    results.add(new SubTaskResult(false, "任务执行失败", e.getMessage()));
                }
            }

            // 4. 构建汇总结果
            return buildBatchResponse(tasks, results);

        } catch (Exception e) {
            log.error("批量任务执行失败", e);
            return buildErrorResponse("批量任务执行失败: " + e.getMessage(),
                    "请检查任务列表是否合理");
        }
    }

    /**
     * 加载上下文文件
     */
    private String loadContextFiles(List<String> files) {
        if (files == null || files.isEmpty()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("\n\n========== 上下文文件 ==========\n\n");

        for (String file : files) {
            // 实际实现需要调用 ReadToolConfig 或类似工具
            // 这里只记录需要的文件
            sb.append("## 文件: ").append(file).append("\n");
            sb.append("[文件内容需要在实际 Agent 调用时获取]\n\n");
        }

        return sb.toString();
    }

    /**
     * 构建完整任务描述
     */
    private String buildFullTask(String taskPrompt, String contextContent) {
        StringBuilder sb = new StringBuilder();
        sb.append("请执行以下任务:\n\n");
        sb.append(taskPrompt);

        if (!contextContent.isEmpty()) {
            sb.append("\n\n");
            sb.append(contextContent);
        }

        sb.append("\n\n完成后，请返回 Markdown 格式的摘要，包括:\n");
        sb.append("- 任务目标\n");
        sb.append("- 执行步骤\n");
        sb.append("- 结果/发现\n");
        sb.append("- 遇到的问题（如果有）");

        return sb.toString();
    }

    /**
     * 执行子任务
     * 注意：这是框架代码，实际需要集成具体的 Agent 调用逻辑
     */
    private SubTaskResult executeSubTask(String task) {
        // 这里应该调用实际的 Agent 来执行任务
        // 暂时返回框架代码占位

        log.info("收到子任务执行请求: {}", task.substring(0, Math.min(100, task.length())));

        // 模拟执行
        // 实际实现应该：
        // 1. 创建一个新的 Agent Session
        // 2. 传入任务描述
        // 3. 等待执行完成
        // 4. 提取结果摘要

        // 占位返回
        return new SubTaskResult(
                true,
                "子任务已接收",
                "任务描述: " + task.substring(0, Math.min(200, task.length())) + "...\n\n" +
                        "⚠️ 注意: 这是一个框架实现，实际的子任务执行需要集成具体的 Agent 框架（如 Ollama、OpenAI API 等）"
        );
    }

    /**
     * 构建单个任务成功响应
     */
    private String buildSuccessResponse(String taskPrompt, SubTaskResult result) {
        StringBuilder sb = new StringBuilder();
        sb.append("✅ 子任务执行完成\n\n");
        sb.append("─────────────────────────────────────────\n\n");
        sb.append("### 任务描述\n");
        sb.append(taskPrompt).append("\n\n");
        sb.append("### 执行结果\n");
        sb.append(result.output()).append("\n");

        return sb.toString();
    }

    /**
     * 构建单个任务失败响应
     */
    private String buildFailureResponse(String taskPrompt, SubTaskResult result) {
        StringBuilder sb = new StringBuilder();
        sb.append("❌ 子任务执行失败\n\n");
        sb.append("─────────────────────────────────────────\n\n");
        sb.append("### 任务描述\n");
        sb.append(taskPrompt).append("\n\n");
        sb.append("### 错误信息\n");
        sb.append(result.error()).append("\n\n");
        sb.append("### 输出内容\n");
        sb.append(result.output()).append("\n");

        return sb.toString();
    }

    /**
     * 构建批量任务响应
     */
    private String buildBatchResponse(List<String> tasks, List<SubTaskResult> results) {
        StringBuilder sb = new StringBuilder();
        sb.append("📊 批量任务执行完成\n\n");
        sb.append("─────────────────────────────────────────\n\n");

        int successCount = (int) results.stream().filter(SubTaskResult::success).count();
        sb.append("### 统计\n");
        sb.append("- 总任务数: ").append(tasks.size()).append("\n");
        sb.append("- 成功: ").append(successCount).append("\n");
        sb.append("- 失败: ").append(tasks.size() - successCount).append("\n\n");

        sb.append("### 详细结果\n\n");

        for (int i = 0; i < results.size(); i++) {
            SubTaskResult r = results.get(i);
            sb.append("--- 任务 #").append(i + 1).append(" ---\n");
            sb.append("**描述**: ").append(tasks.get(i).substring(0, Math.min(100, tasks.get(i).length()))).append("\n");
            sb.append("**状态**: ").append(r.success() ? "✅ 成功" : "❌ 失败").append("\n");
            sb.append("**结果**: ").append(r.output()).append("\n\n");
        }

        return sb.toString();
    }

    /**
     * 构建错误响应
     */
    private String buildErrorResponse(String error, String suggestion) {
        return "❌ " + error + "\n\n" +
                "💡 建议: " + suggestion;
    }

    /**
     * 子任务结果
     */
    private record SubTaskResult(boolean success, String output, String error) {
    }
}
