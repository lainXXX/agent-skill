package top.javarem.skillDemo.advisor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.document.Document;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import top.javarem.skillDemo.config.ContextCompressionProperties;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.stream.Collectors;

@Component
@Slf4j
public class ContextCompressionAdvisor implements CallAdvisor, StreamAdvisor {

    private final ChatClient contextCompressionClient;

    private final ContextCompressionProperties properties;

    private final ThreadPoolExecutor threadPoolExecutor;

    private final JdbcTemplate jdbcTemplate;

    private final VectorStore vectorStore;

    //   翻译：你将长对话压缩成简洁、事实性的摘要。捕获关键决策、实体、意图和未解决事项。
    private final String summarySystemPrompt = """
            You are a Context Compression Engine. Your task is to update the system's long-term memory based on the ongoing conversation.
                        
            Inputs provided to you may contain an <existing_summary> and recent <new_messages>.
                        
            # Requirements:
            1. MERGE: If an existing summary exists, seamlessly integrate new developments into it. Do NOT lose critical early decisions or constraints.
            2. RETAIN: Keep exact file paths, commands, code structure decisions, and resolved bugs.
            3. PRUNE: Remove outdated next steps that have now been completed. Exclude all conversational filler.
            4. FORMAT: Use dense Markdown bullet points.
                        
            # Constraints:
            - Do NOT call any tools.
            - Do NOT include introductory phrases like "Here is the summary".
            - Output ONLY the raw, updated summary content.
            """;

    public ContextCompressionAdvisor(@Qualifier("contextCompressionClient") ChatClient contextCompressionClient, ContextCompressionProperties properties, ThreadPoolExecutor threadPoolExecutor, JdbcTemplate jdbcTemplate, VectorStore vectorStore) {
        this.contextCompressionClient = contextCompressionClient;
        this.properties = properties;
        this.threadPoolExecutor = threadPoolExecutor;
        this.jdbcTemplate = jdbcTemplate;
        this.vectorStore = vectorStore;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        ChatClientResponse response = chain.nextCall(request);
        return after(request, response);
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest chatClientRequest, StreamAdvisorChain streamAdvisorChain) {
        return null;
    }

    @Override
    public String getName() {
        return "ContextCompressionAdvisor";
    }

    @Override
    public int getOrder() {
        return 4000;
    }

    private ChatClientResponse after(ChatClientRequest request, ChatClientResponse response) {
        if (!properties.isEnabled()) {
            log.info("上下文压缩功能未启用");
            return response;
        }
        List<Message> messages = new ArrayList<>(request.prompt().getInstructions());
        // 获取本次对话返回的 Assistant 消息
        String lastAssistantMessage = response.chatResponse().getResult().getOutput().getText();
        messages.add(new AssistantMessage(lastAssistantMessage));
        List<Message> conversationMessage = messages.stream().filter(m -> m instanceof UserMessage || m instanceof AssistantMessage).collect(Collectors.toList());

        if (isCompressionRequired(conversationMessage)) {
            String conversationId = (String) request.context().get(ChatMemory.CONVERSATION_ID);
            log.info("上下文已达到压缩阈值，进行压缩处理 会话ID {}", conversationId);
            int head = properties.getKeepEarliest();
            int tail = properties.getKeepRecent();
            List<Message> toSummarize = new ArrayList<>(conversationMessage.subList(head, conversationMessage.size() - tail));
            threadPoolExecutor.execute(() -> {
                String summarizedContext = summarize(toSummarize);
                saveSummary(conversationId, summarizedContext);
                // 删除中间历史记录
                deleteRecords(conversationId, head, tail);

            });

        }
        return response;
    }

    /**
     * 判断当前 Prompt 是否达到需要进行上下文压缩的临界点
     *
     * @return true 表示需要立即进行压缩处理
     */
    public boolean isCompressionRequired(List<Message> messages) {
        long tokenCount = estimateTokens(messages);
        long contextThreshold = new BigDecimal(properties.getContextWindow()).multiply(properties.getThreshold()).longValue();
        // 如果当前对话的 token 数量未达到阈值，则不进行压缩
        if (tokenCount <= contextThreshold) return false;
        // 当总消息数小于等于保留数时，才不需要压缩
        if (messages.size() <= properties.getKeepEarliest() + properties.getKeepRecent()) return false;
        return true;
    }

    /**
     * 调用轻量大模型对话进行压缩
     */
    private String summarize(List<Message> messages) {
        messages.add(0, new SystemMessage(summarySystemPrompt));
        return contextCompressionClient
                .prompt()
                .messages(messages)
                .options(OpenAiChatOptions.builder()
                        // 设置低温度，输出结果稳定
                        .temperature(0.2)
                        .maxTokens(1024)
                        .build())
                .call()
                .content();
    }

    /**
     * 估算消息的 token 数量（粗略估算）
     * 中文约 1 字符/token，英文约 0.75 单词/token
     */
    private long estimateTokens(List<Message> messages) {
        if (messages == null || messages.isEmpty()) {
            return 0;
        }


        int totalChars = 0;
        for (Message msg : messages) {
            String content = msg.getText();
            if (content != null) {
                totalChars += content.length();
            }
        }
        // 粗略估算token
        return (long) (totalChars * 0.75);
    }

    /**
     * 删除中间历史记录
     * @param conversationId 会话ID
     * @param keepHead 保留头部记录数
     * @param keepTail 保留尾部记录数
     */
    public void deleteRecords(String conversationId, int keepHead, int keepTail) {
        String sql = "DELETE FROM spring_ai_chat_memory WHERE conversation_id = ? " +
                "AND id NOT IN (" +
                "  SELECT id FROM (SELECT id FROM spring_ai_chat_memory WHERE conversation_id = ? ORDER BY id ASC LIMIT ?) as h " +
                "  UNION " +
                "  SELECT id FROM (SELECT id FROM spring_ai_chat_memory WHERE conversation_id = ? ORDER BY id DESC LIMIT ?) as t" +
                ")";

        int deletedCount = jdbcTemplate.update(sql,
                conversationId,
                conversationId, keepHead,
                conversationId, keepTail
        );

        log.info("压缩完成，共删除了 {} 条中间历史记录。", deletedCount);
    }

    /**
     * 将摘要保存到向量数据库
     *
     * @param conversationId 会话ID
     * @param summary        摘要内容
     */
    private void saveSummary(String conversationId, String summary) {
        try {
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("conversation_id", conversationId);
            metadata.put("type", "summary");
            metadata.put("timestamp", System.currentTimeMillis());

            // 使用 UUID 作为 ID
            Document document = Document.builder()
                    .id(UUID.randomUUID().toString())
                    .text(summary)
                    .metadata(metadata)
                    .build();

            vectorStore.add(List.of(document));
            log.info("摘要已存入向量数据库, conversationId: {}", conversationId);
        } catch (Exception e) {
            log.error("存入向量数据库失败: {}", e.getMessage(), e);
        }
    }
}