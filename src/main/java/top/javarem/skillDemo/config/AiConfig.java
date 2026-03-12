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

import java.util.Map;

@Configuration
public class AiConfig {

    /**
     * OpenAI ChatClient
     */
    @Bean
    public ChatClient openAiChatClient(OpenAiChatModel openAiChatModel,
                                       ChatMemory chatMemory,
                                       SkillActivationAdvisor skillActivationAdvisor, // 注入
                                       MessageFormatAdvisor messageFormatAdvisor) {    // 注入
        return ChatClient.builder(openAiChatModel)
                .defaultSystem("你是一个来自 OpenAI 的助手")
                // 🚀 设置默认工具上下文，防止工具因缺少上下文而崩溃
                .defaultToolContext(Map.of("debug", true))
                .defaultAdvisors(
                        // 1. 打印最原始的请求
//                        new SimpleLoggerAdvisor(),
                        // 2. 拉取历史记忆
                        MessageChatMemoryAdvisor.builder(chatMemory).build(),
                        // 3. 匹配技能
                        skillActivationAdvisor,
                        // 4. 重排消息格式并修正角色顺序
                        messageFormatAdvisor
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
