package top.javarem.skillDemo.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.memory.repository.jdbc.JdbcChatMemoryRepository;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.ai.zhipuai.ZhiPuAiEmbeddingModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import top.javarem.skillDemo.advisor.ContextCompressionAdvisor;
import top.javarem.skillDemo.advisor.MessageFormatAdvisor;
import top.javarem.skillDemo.advisor.SkillActivationAdvisor;

import java.util.Map;

@Configuration
public class AiConfig {

    //   翻译：你将长对话压缩成简洁、事实性的摘要。捕获关键决策、实体、意图和未解决事项。
    private final String summarySystemPrompt = """
            You compress long conversations into a concise, factual summary. 
            Capture key decisions, entities, intents, and unresolved items.
            """;

    private final static String SYSTEM_PROMPT = """
            你是一个具备高度自主能力的 Agent。在处理用户问题时，请遵循 ReAct 模式：
                        
            1. Thought: 分析用户问题，思考我是否拥有完成任务所需的信息。
            2. Action: 如果信息不足，决定调用哪个工具，并输出参数。
            3. Observation: 观察工具返回的结果。
            4. Thought: 根据结果进行推理。如果任务未完成，重复上述 Action；如果完成，给出最终回答。
                        
            请注意：
            - 永远不要猜测数据，不知道就去查。
            - 如果工具返回错误，请在 Thought 中分析原因并尝试不同的参数或工具。
            - 最终回答请在 Thought 后给出。
            """;

    /**
     * OpenAI ChatClient
     */
    @Bean
    public ChatClient openAiChatClient(OpenAiChatModel openAiChatModel,
                                       ChatMemory chatMemory,
                                       SkillActivationAdvisor skillActivationAdvisor, // 注入
                                       MessageFormatAdvisor messageFormatAdvisor,
                                       ContextCompressionAdvisor contextCompressionAdvisor) {    // 注入
        return ChatClient.builder(openAiChatModel)
                .defaultSystem(SYSTEM_PROMPT)
                // 🚀 设置默认工具上下文，防止工具因缺少上下文而崩溃
                .defaultToolContext(Map.of("debug", true))
                .defaultAdvisors(
                        // 1. 打印最原始的请求
//                        new SimpleLoggerAdvisor(),
                        // 2. 拉取历史记忆
                        MessageChatMemoryAdvisor.builder(chatMemory).order(2000).build(),
                        // 3. 匹配技能
                        skillActivationAdvisor,
                        // 4. 重排消息格式并修正角色顺序
                        messageFormatAdvisor,
                        contextCompressionAdvisor
                )
                .build();
    }

    @Bean
    public ChatClient contextCompressionClient(OpenAiChatModel openAiChatModel) {    // 注入
        return ChatClient.builder(openAiChatModel)
                .build();
    }

    @Bean
    public ChatMemory chatMemory(JdbcChatMemoryRepository jdbcRepo) {
        // 创建一个滑动窗口记忆：使用 Postgres 存储，保留最近 20 条消息
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(jdbcRepo)
                .maxMessages(20)
                .build();
    }

    /**
     * Vector Store
     */
    @Bean
    public VectorStore vectorStore(@Qualifier("zhiPuAiEmbeddingModel") ZhiPuAiEmbeddingModel zhiPuAiEmbeddingModel) {
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setDriverClassName("org.postgresql.Driver");
        dataSource.setJdbcUrl("jdbc:postgresql://117.72.210.49:15432/springai");
        dataSource.setUsername("postgres");
        dataSource.setPassword("Lain_007");
        dataSource.setMaximumPoolSize(5);
        dataSource.setMinimumIdle(2);

        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        return PgVectorStore.builder(jdbcTemplate, zhiPuAiEmbeddingModel)
                .dimensions(1024)
                .initializeSchema(true)
                .build();
    }
}
