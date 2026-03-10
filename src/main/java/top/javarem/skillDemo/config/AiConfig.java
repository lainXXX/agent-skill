package top.javarem.skillDemo.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.memory.repository.jdbc.JdbcChatMemoryRepository;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.ai.zhipuai.ZhiPuAiEmbeddingModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import top.javarem.skillDemo.advisor.MessageFormatAdvisor;
import top.javarem.skillDemo.advisor.SkillActivationAdvisor;
import top.javarem.skillDemo.service.SkillActivationService;

@Configuration
public class AiConfig {

    /**
     * OpenAI ChatClient
     */
    @Bean
    public ChatClient openAiChatClient(OpenAiChatModel openAiChatModel, VectorStore vectorStore, ChatMemory chatMemory) {
        return ChatClient.builder(openAiChatModel)
                .defaultSystem("你是一个来自 OpenAI 的助手")
                // 添加日志 advisor 打印发送到 AI 的 prompt
                .defaultAdvisors(
                        // 1. 先拉历史记录
                        MessageChatMemoryAdvisor.builder(chatMemory).build(),
                        // 2. 再根据上下文匹配技能（它可能会产生新的 System 信息）
                        new SkillActivationAdvisor(vectorStore),
                        // 3. 【核心】最后执行重排逻辑，把所有的 System 挪到第 0 位
                        // new MessageFormatAdvisor(),  // TODO: 暂时禁用排查问题
                        // 4. 打印最终发给 AI 的样子（用于验证）
                        new SimpleLoggerAdvisor()

                )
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
