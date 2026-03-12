package top.javarem.skillDemo.config.tool.webSearch;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import top.javarem.skillDemo.config.tool.AgentTool;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 网络搜索工具
 * 按照 Spring AI Tool 开发规范实现
 */
@Component
@Slf4j
public class WebSearchToolConfig implements AgentTool {

    @Value("${spring.ai.tool.search.api-key:}")
    private String apiKey;

    @Value("${spring.ai.tool.search.max-results:5}")
    private int maxResults;

    /**
     * 单条结果最大字符数（防止 Token 爆炸）
     */
    private static final int MAX_CONTENT_LENGTH = 500;

    /**
     * 总结果最大字符数
     */
    private static final int MAX_TOTAL_LENGTH = 3000;

    /**
     * 执行网络搜索
     *
     * @param query       搜索关键词
     * @param maxResults  最大结果数（可选，默认 5）
     * @param context     工具上下文
     * @return 搜索结果
     */
    @Tool(description = "在互联网上搜索实时信息、新闻、技术文档或事实。当本地知识库无法回答、需要最新信息或实时数据时调用此工具。")
    public String webSearch(
            @ToolParam(description = "搜索关键词或问题内容。建议使用具体的关键词而非完整句子，以获得更精准的结果") String query,

            @ToolParam(description = "最大返回结果数，防止返回过多内容。默认 5 条，最大 10 条", required = false) Integer maxResults,

            ToolContext context) {

        // 1. 归一化输入：剥离 Markdown 反引号
        String normalizedQuery = query.replaceAll("`", "").trim();

        // 2. 查询词校验
        if (normalizedQuery.isBlank()) {
            throw new RuntimeException(
                    "错误：搜索关键词不能为空。\n" +
                    "建议：请提供有效的搜索关键词，如技术术语、人名、事件等。"
            );
        }

        // 3. 结果数校验
        int limit = (maxResults != null && maxResults > 0) ? Math.min(maxResults, 10) : this.maxResults;

        // 4. API Key 检查
        if (apiKey == null || apiKey.isBlank()) {
            throw new RuntimeException(
                    "错误：搜索引擎 API Key 未配置。\n" +
                    "请在配置文件中设置 'spring.ai.tool.search.api-key'。\n" +
                    "提示：本工具支持 Tavily 搜索引擎。"
            );
        }

        try {
            log.info("🌐 [Tool 执行] 正在联网搜索: {}", normalizedQuery);

            // 5. 调用搜索 API
            RestClient restClient = RestClient.builder()
                    .baseUrl("https://api.tavily.com")
                    .build();

            Map<String, Object> response = restClient.post()
                    .uri("/search")
                    .body(Map.of(
                            "api_key", apiKey,
                            "query", normalizedQuery,
                            "search_depth", "basic",
                            "max_results", limit
                    ))
                    .retrieve()
                    .body(Map.class);

            // 6. 响应校验
            if (response == null || !response.containsKey("results")) {
                return "搜索完成，但没有找到相关结果。\n" +
                        "建议：\n" +
                        "1. 尝试使用更通用的关键词\n" +
                        "2. 检查网络连接是否正常\n" +
                        "3. 稍后重试";
            }

            // 7. 格式化结果（带截断）
            @SuppressWarnings("unchecked")
            List<Map<String, String>> results = (List<Map<String, String>>) response.get("results");

            if (results.isEmpty()) {
                return "未找到与 '" + normalizedQuery + "' 相关的网络结果。\n" +
                        "建议：尝试使用不同的关键词或更通用的搜索词。";
            }

            String formattedResults = formatSearchResults(results);

            log.info("✅ 搜索成功，找到 {} 条结果", results.size());
            return "🌐 互联网搜索结果（共 " + results.size() + " 条）：\n\n" + formattedResults;

        } catch (Exception e) {
            log.error("联网搜索异常", e);

            String errorMsg = e.getMessage();
            if (errorMsg != null && errorMsg.contains("401")) {
                throw new RuntimeException(
                        "搜索 API 认证失败：API Key 可能已过期或无效。\n" +
                        "请检查配置文件中的 'spring.ai.tool.search.api-key' 是否正确。"
                );
            }

            if (errorMsg != null && errorMsg.contains("timeout")) {
                throw new RuntimeException(
                        "搜索请求超时：请检查网络连接后重试。\n" +
                        "建议：\n" +
                        "1. 检查网络是否稳定\n" +
                        "2. 稍后重试\n" +
                        "3. 尝试减少搜索结果数量"
                );
            }

            throw new RuntimeException(
                    "联网搜索异常: " + errorMsg + "\n" +
                    "建议：请检查网络连接后重试，或稍后再试。"
            );
        }
    }

    /**
     * 格式化搜索结果（带截断）
     */
    private String formatSearchResults(List<Map<String, String>> results) {
        StringBuilder sb = new StringBuilder();

        for (int i = 0; i < results.size(); i++) {
            Map<String, String> res = results.get(i);
            String title = res.getOrDefault("title", "无标题");
            String url = res.getOrDefault("url", "");
            String content = res.getOrDefault("content", "");

            // 截断过长的内容
            if (content.length() > MAX_CONTENT_LENGTH) {
                content = content.substring(0, MAX_CONTENT_LENGTH) + "...";
            }

            sb.append(String.format("%d. **[%s](%s)**\n%s\n",
                    i + 1, title, url, content));

            // 检查总长度，防止 Token 爆炸
            if (sb.length() > MAX_TOTAL_LENGTH) {
                sb.append("\n[结果已截断，已达到最大输出长度...]");
                break;
            }
        }

        return sb.toString();
    }
}
