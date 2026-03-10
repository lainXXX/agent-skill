package top.javarem.skillDemo.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Skill 激活服务 - 两层筛选机制
 * <p>
 * 第一层：向量初步筛选（Vector Filtering）- 低成本、高通量
 * 第二层：模型意图二次确认（LLM Re-ranking）- 高准确度
 */
@Slf4j
@Service
public class SkillActivationService {

    private final VectorStore vectorStore;
    private final ResourceLoader resourceLoader;

    @Value("${skill.activation.vector-threshold:0.45}")
    private double vectorThreshold;

    @Value("${skill.activation.top-k:5}")
    private int topK;

    public SkillActivationService(VectorStore vectorStore, ResourceLoader resourceLoader, ChatClient chatClient) {
        this.vectorStore = vectorStore;
        this.resourceLoader = resourceLoader;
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
            return null;
        }

        List<SkillCandidate> candidates = results.stream()
                .filter(doc -> doc.getMetadata().containsKey("skillName"))
                .map(doc -> new SkillCandidate(
                        (String) doc.getMetadata().get("skillName"),
                        doc.getText(),
                        (String) doc.getMetadata().get("filePath"),
                        doc.getScore()
                ))
                .collect(Collectors.toList());
        // 在业务逻辑中转换
        List<SkillCandidate> contextList = candidates.stream()
                .map(c -> new SkillCandidate(c.skillName(), c.description(), c.filePath(), c.score()))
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
