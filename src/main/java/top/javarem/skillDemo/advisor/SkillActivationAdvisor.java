package top.javarem.skillDemo.advisor;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import top.javarem.skillDemo.service.SkillActivationService;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Skill 激活 Advisor
 * 负责根据用户输入动态激活相关技能并注入到上下文中
 */
@Component
@Slf4j
public class SkillActivationAdvisor implements CallAdvisor, StreamAdvisor {

    private final VectorStore vectorStore;

    @Value("${skill.activation.vector-threshold:0.2}")
    private double vectorThreshold = 0.2;

    @Value("${skill.activation.top-k:5}")
    private int topK = 5;

    public SkillActivationAdvisor(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        // 1. 在发送前增强请求
        ChatClientRequest processedRequest = before(request);
        // 2. 继续执行链
        return chain.nextCall(processedRequest);
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        // 1. 在发送前增强请求（逻辑与同步一致）
        ChatClientRequest processedRequest = before(request);
        // 2. 继续执行流式链
        return chain.nextStream(processedRequest);
    }

    /**
     * 核心逻辑：在请求发送给 AI 之前，匹配技能并注入系统提示词
     */
    private ChatClientRequest before(ChatClientRequest request) {
        // 是否跳过技能匹配
        Boolean skip = (Boolean) request.context().getOrDefault("is_skip_skill", false);
        if (skip) return request;
        log.info("Matching skills for user prompt: {}", request.prompt().getUserMessage().getText());
        Prompt prompt = request.prompt();
        String userPrompt = prompt.getUserMessage().getText();

        // 1. 语义匹配：找出相关的技能 JSON
        String relevantSkillsJson = matchRelevantSkills(userPrompt);

        // 2. 如果没匹配到，原样返回，不增加额外 Token 消耗
        if (relevantSkillsJson == null || "[]".equals(relevantSkillsJson)) {
            return request;
        }

        // 3. 增强系统提示词 (System Message)
        // 注意：prompt.getSystemMessage().getText() 拿到了当前已有的系统指令
        String currentSystemPrompt = prompt.getSystemMessage().getText();
        String newSystemPrompt = """
                %s
                ---
                【上下文增强】以下是根据用户问题筛选出的候选技能列表（JSON格式）：
                %s
                请优先根据上述技能列表的信息来回答用户的问题。
                """.formatted(currentSystemPrompt, relevantSkillsJson);

        // 4. 使用 Prompt 类的内置方法生成新的 Prompt
        Prompt augmentedPrompt = prompt.augmentSystemMessage(newSystemPrompt);

        // 5. 使用 mutate 构建并返回新的请求对象
        return request.mutate()
                .prompt(augmentedPrompt)
                .build();
    }

    @Override public String getName() { return "SkillMatchAdvisor"; }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    /**
     * 匹配用户意向Skill列表
     *
     * @param userInput  用户输入
     * @return 匹配的 Skill 信息（如果存在）
     */
    public String matchRelevantSkills(String userInput) {

        SearchRequest searchRequest = SearchRequest.builder()
                .query(userInput)
                .filterExpression("type == 'skill'")
                .topK(topK)
                .similarityThreshold(vectorThreshold)
                .build();

        List<Document> results = vectorStore.similaritySearch(searchRequest);

        if (results.isEmpty()) {
            return "[]";
        }

        List<SkillActivationService.SkillCandidate> candidates = results.stream()
                .filter(doc -> doc.getMetadata().containsKey("skillName"))
                .map(doc -> new SkillActivationService.SkillCandidate(
                        (String) doc.getMetadata().get("skillName"),
                        doc.getText(),
                        (String) doc.getMetadata().get("filePath"),
                        doc.getScore()
                ))
                .collect(Collectors.toList());
        // 在业务逻辑中转换
        List<SkillActivationService.SkillCandidate> contextList = candidates.stream()
                .map(c -> new SkillActivationService.SkillCandidate(c.skillName(), c.description(), c.filePath(), c.score()))
                .toList();

        ObjectMapper objectMapper = new ObjectMapper();
        String candidatesJson = "";
        try {
            candidatesJson = objectMapper.writeValueAsString(contextList);
        } catch (JsonProcessingException e) {
            candidatesJson = "[]"; // 异常处理
        }
        return candidatesJson;
    }

    /**
     * 技能候选
     * @param skillName 技能名称
     * @param description 技能描述
     * @param filePath 技能文件路径
     * @param score 向量相似度分数
     */
    public record SkillCandidate(
            String skillName,
            String description,
            String filePath,
            double score
    ) {}

}
