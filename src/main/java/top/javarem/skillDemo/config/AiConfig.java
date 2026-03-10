package top.javarem.skillDemo.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.ai.zhipuai.ZhiPuAiEmbeddingModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import top.javarem.skillDemo.advisor.SkillActivationAdvisor;
import top.javarem.skillDemo.service.SkillActivationService;

@Configuration
public class AiConfig {

    /**
     * OpenAI ChatClient
     */
    @Bean
    public ChatClient openAiChatClient(OpenAiChatModel openAiChatModel, VectorStore vectorStore) {
        return ChatClient.builder(openAiChatModel)
                .defaultSystem("你是一个来自 OpenAI 的助手")
                // 添加日志 advisor 打印发送到 AI 的 prompt
                .defaultAdvisors(
                        new SimpleLoggerAdvisor(),
                        new SkillActivationAdvisor(vectorStore)
                )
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
