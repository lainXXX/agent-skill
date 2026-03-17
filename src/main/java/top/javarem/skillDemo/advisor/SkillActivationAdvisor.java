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
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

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

        Prompt prompt = request.prompt();
        String userPrompt = prompt.getUserMessage().getText();

        // 1. 语义匹配：找出相关的技能
        String formattedSkills = matchRelevantSkills(userPrompt);

        // 2. 如果没匹配到，原样返回，不增加额外 Token 消耗
        if (formattedSkills == null || "".equals(formattedSkills)) {
            return request;
        }
        // 获取当前系统提示词
        String currentSystemPrompt = prompt.getSystemMessage().getText();
        // 3. 构建带有明确 XML 标签边界的系统指令
        // 这里模拟了你提供的 Claude Code 风格，并结合了项目上下文
        String newSystemPrompt = """
                %s
                
                <available_skills>
                
                Your personal library of proven techniques, patterns, and tools is at `~/.claude/skills/`.
                              
                Browse categories: `ls ~/.claude/skills/`
                Search: `grep -r "keyword" ~/.claude/skills/ --include="SKILL.md"`
                READ: Use `read` tool with `filePath="~/.claude/skills/<skillName>/SKILL.md"`.
                
                <skill_descriptions>
                %s
                </skill_descriptions>
                </available_skills>
                
                请在回复或执行任务时，优先参考并应用上述技能列表中的规范和建议。
                """.formatted(currentSystemPrompt, formattedSkills);

        // 4. 手动构造新的 Prompt
        List<Message> messages = prompt.getInstructions();
        messages.removeIf(m -> m.getMessageType() == MessageType.SYSTEM);
        messages.add(0, new SystemMessage(newSystemPrompt));
        Prompt augmentedPrompt = new Prompt(messages, prompt.getOptions());
        // 5. 使用 mutate 构建并返回新的请求对象
        return request.mutate()
                .prompt(augmentedPrompt)
                .build();
    }

    @Override public String getName() { return "SkillMatchAdvisor"; }

    @Override
    public int getOrder() {
        return 3000;
    }

    /**
     * 匹配用户意向Skills
     * 匹配并格式化为 "- skill: xxx\n  description: xxx" 风格的字符串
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
            return "";
        }

        // 使用 StringBuilder 拼接成类似 yaml list 的文本结构
        StringBuilder sb = new StringBuilder();
        for (Document doc : results) {
            if (doc.getMetadata().containsKey("skillName")) {
                String skillName = (String) doc.getMetadata().get("skillName");
                // 清理描述文本中的换行，保持格式整洁
                String description = doc.getText().replace("\n", " ").trim();

                // 【核心修改点】按照你提供的结构拼装
                sb.append("- skill: ").append(skillName).append("\n")
                        .append("  description: ").append(description).append("\n")
                        .append("  path: ").append(doc.getMetadata().get("path")).append("\n\n")
                ;
            }
        }

        return sb.toString().trim();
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
