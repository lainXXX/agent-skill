package top.javarem.skillDemo.config.tool;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.*;

/**
 * WebSearch 网络搜索工具
 * 自主检索报错原因、官方文档或最新依赖版本
 */
@Component
@Slf4j
public class WebSearchToolConfig implements AgentTool {

    /**
     * 最大返回结果数
     */
    private static final int MAX_RESULTS = 5;

    /**
     * 搜索 API 地址（这里使用 DuckDuckGo 作为示例）
     */
    private static final String SEARCH_API = "https://html.duckduckgo.com/html/";

    private final HttpClient httpClient;

    public WebSearchToolConfig() {
        this.httpClient = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    /**
     * 执行网络搜索
     *
     * @param query 搜索关键词
     * @param site 限定搜索站点（可选），如 stackoverflow.com
     * @return 搜索结果列表
     */
    @Tool(name = "web_search", description = "网络搜索。适用：查报错/文档/最新信息。返回：标题+链接+摘要")
    public String webSearch(
            @ToolParam(description = "搜索关键词。建议英文") String query,
            @ToolParam(description = "限定站点。可选", required = false) String site) {
        log.info("执行网络搜索: query={}, site={}", query, site);
        // 1. 参数校验
        if (query == null || query.trim().isEmpty()) {
            return buildErrorResponse("搜索关键词不能为空", "请提供有效的搜索内容");
        }

        String normalizedQuery = query.trim();

        // 2. 构建搜索查询
        String searchQuery = normalizedQuery;
        if (site != null && !site.trim().isEmpty()) {
            searchQuery = normalizedQuery + " site:" + site.trim();
        }

        // 3. 执行搜索
        try {
            List<SearchResult> results = performSearch(searchQuery);

            if (results.isEmpty()) {
                return buildEmptyResponse(normalizedQuery, site);
            }

            return buildSuccessResponse(results, normalizedQuery, site);

        } catch (Exception e) {
            log.error("网络搜索失败: query={}", normalizedQuery, e);
            return buildErrorResponse("搜索失败: " + e.getMessage(),
                    "请检查网络连接或尝试更简单的关键词");
        }
    }

    /**
     * 执行搜索
     */
    private List<SearchResult> performSearch(String query) throws IOException, InterruptedException {
        // 构建表单数据
        String formData = "q=" + URI.create(query) + "&b=&ff=";

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(SEARCH_API))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .POST(HttpRequest.BodyPublishers.ofString(formData))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("搜索请求失败，状态码: " + response.statusCode());
        }

        return parseSearchResults(response.body());
    }

    /**
     * 解析搜索结果
     */
    private List<SearchResult> parseSearchResults(String html) throws UnsupportedEncodingException {
        List<SearchResult> results = new ArrayList<>();

        // 简单的 HTML 解析（提取搜索结果）
        String[] lines = html.split("\n");
        boolean inResult = false;
        String title = "";
        String link = "";
        String snippet = "";

        for (int i = 0; i < lines.length && results.size() < MAX_RESULTS; i++) {
            String line = lines[i];

            // 提取标题
            if (line.contains("result__a") || line.contains("result__title")) {
                int start = line.indexOf(">");
                int end = line.lastIndexOf("<");
                if (start >= 0 && end > start) {
                    title = cleanHtml(line.substring(start + 1, end));
                }
            }

            // 提取链接
            if (line.contains("result__url")) {
                int hrefStart = line.indexOf("href=\"");
                if (hrefStart >= 0) {
                    int hrefEnd = line.indexOf("\"", hrefStart + 6);
                    if (hrefEnd > hrefStart) {
                        String href = line.substring(hrefStart + 6, hrefEnd);
                        // 解码 URL
                        link = java.net.URLDecoder.decode(href, "UTF-8");
                        // 移除 DuckDuckGo Redirect
                        if (link.contains("uddg=")) {
                            int uddgStart = link.indexOf("uddg=") + 5;
                            link = link.substring(uddgStart);
                        }
                    }
                }
            }

            // 提取摘要
            if (line.contains("result__snippet")) {
                int start = line.indexOf(">");
                int end = line.lastIndexOf("<");
                if (start >= 0 && end > start) {
                    snippet = cleanHtml(line.substring(start + 1, end));
                }
            }

            // 完整结果判断
            if (!title.isEmpty() && !link.isEmpty()) {
                // 检查是否已存在相同结果
                String finalLink = link;
                boolean exists = results.stream().anyMatch(r -> r.link().equals(finalLink));
                if (!exists && isValidUrl(link)) {
                    results.add(new SearchResult(
                            title.isEmpty() ? "无标题" : title,
                            link,
                            snippet.isEmpty() ? "无摘要" : snippet
                    ));
                }
                title = "";
                link = "";
                snippet = "";
            }
        }

        return results;
    }

    /**
     * 清理 HTML 标签
     */
    private String cleanHtml(String text) {
        return text
                .replaceAll("<[^>]+>", "")
                .replaceAll("&amp;", "&")
                .replaceAll("&lt;", "<")
                .replaceAll("&gt;", ">")
                .replaceAll("&quot;", "\"")
                .replaceAll("&#39;", "'")
                .replaceAll("&nbsp;", " ")
                .trim();
    }

    /**
     * 验证 URL 是否有效
     */
    private boolean isValidUrl(String url) {
        return url != null && (url.startsWith("http://") || url.startsWith("https://"));
    }

    /**
     * 构建成功响应
     */
    private String buildSuccessResponse(List<SearchResult> results, String query, String site) {
        StringBuilder sb = new StringBuilder();
        sb.append("🔍 搜索结果: \"").append(query).append("\"\n");

        if (site != null && !site.trim().isEmpty()) {
            sb.append("📍 限定站点: ").append(site).append("\n");
        }

        sb.append("📊 共找到 ").append(results.size()).append(" 个结果:\n\n");

        for (int i = 0; i < results.size(); i++) {
            SearchResult r = results.get(i);
            sb.append("--- ").append(i + 1).append(" ---\n");
            sb.append("📌 ").append(r.title()).append("\n");
            sb.append("🔗 ").append(r.link()).append("\n");
            sb.append("📝 ").append(r.snippet()).append("\n\n");
        }

        return sb.toString();
    }

    /**
     * 构建空结果响应
     */
    private String buildEmptyResponse(String query, String site) {
        return "🔍 搜索结果: \"" + query + "\"\n\n" +
                "❌ 未找到相关结果\n\n" +
                "建议:\n" +
                "  - 尝试使用更通用的关键词\n" +
                "  - 移除站点限定条件\n" +
                "  - 检查拼写是否正确";
    }

    /**
     * 构建错误响应
     */
    private String buildErrorResponse(String error, String suggestion) {
        return "❌ " + error + "\n\n" +
                "💡 建议: " + suggestion;
    }

    /**
     * 搜索结果记录
     */
    private record SearchResult(String title, String link, String snippet) {
    }
}
