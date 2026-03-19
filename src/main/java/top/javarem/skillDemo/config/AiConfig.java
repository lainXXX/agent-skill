package top.javarem.skillDemo.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.memory.repository.jdbc.JdbcChatMemoryRepository;
import org.springframework.ai.minimax.MiniMaxChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.ai.zhipuai.ZhiPuAiEmbeddingModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import top.javarem.skillDemo.advisor.ContextCompressionAdvisor;
import top.javarem.skillDemo.advisor.MessageFormatAdvisor;
import top.javarem.skillDemo.advisor.SkillActivationAdvisor;

import javax.sql.DataSource;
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
    @Primary
    public ChatClient openAiChatClient(MiniMaxChatModel openAiChatModel,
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
    public ChatClient contextCompressionClient(MiniMaxChatModel openAiChatModel) {    // 注入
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
     * 为 PgVector 创建专用的数据源
     */
    @Bean("pgVectorDataSource")
    public DataSource pgVectorDataSource(@Value("${spring.ai.vectorstore.pgvector.datasource.driver-class-name}") String driverClassName,
                                         @Value("${spring.ai.vectorstore.pgvector.datasource.url}") String url,
                                         @Value("${spring.ai.vectorstore.pgvector.datasource.username}") String username,
                                         @Value("${spring.ai.vectorstore.pgvector.datasource.password}") String password,
                                         @Value("${spring.ai.vectorstore.pgvector.datasource.hikari.maximum-pool-size:5}") int maximumPoolSize,
                                         @Value("${spring.ai.vectorstore.pgvector.datasource.hikari.minimum-idle:2}") int minimumIdle,
                                         @Value("${spring.ai.vectorstore.pgvector.datasource.hikari.idle-timeout:30000}") long idleTimeout,
                                         @Value("${spring.ai.vectorstore.pgvector.datasource.hikari.connection-timeout:30000}") long connectionTimeout) {
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setDriverClassName(driverClassName);
        dataSource.setJdbcUrl(url);
        dataSource.setUsername(username);
        dataSource.setPassword(password);
        // 连接池配置
        dataSource.setMaximumPoolSize(maximumPoolSize);
        dataSource.setMinimumIdle(minimumIdle);
        dataSource.setIdleTimeout(idleTimeout);
        dataSource.setConnectionTimeout(connectionTimeout);
        // 确保在启动时连接数据库
        dataSource.setInitializationFailTimeout(1);  // 设置为1ms，如果连接失败则快速失败
        dataSource.setConnectionTestQuery("SELECT 1"); // 简单的连接测试查询
        dataSource.setAutoCommit(true);
        dataSource.setPoolName("PgVectorHikariPool");
        return dataSource;
    }

    /**
     * 为 PgVector 创建专用的 JdbcTemplate
     */
    @Bean("pgVectorJdbcTemplate")
    public JdbcTemplate pgVectorJdbcTemplate(@Qualifier("pgVectorDataSource") DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }

    // PG 专用的 NamedParameterJdbcTemplate
    @Bean
    @Primary
    public NamedParameterJdbcTemplate namedJdbcTemplate(@Qualifier("pgVectorDataSource") DataSource ds) {
        return new NamedParameterJdbcTemplate(ds);
    }

    /**
     * MySQL 创建主数据源
     */
    @Bean("mysqlDataSource")
    @Primary
    public DataSource mysqlDataSource(@Value("${spring.datasource.driver-class-name}") String driverClassName,
                                        @Value("${spring.datasource.url}") String url,
                                        @Value("${spring.datasource.username}") String username,
                                        @Value("${spring.datasource.password}") String password,
                                        @Value("${spring.datasource.hikari.maximum-pool-size:10}") int maximumPoolSize,
                                        @Value("${spring.datasource.hikari.minimum-idle:5}") int minimumIdle,
                                        @Value("${spring.datasource.hikari.idle-timeout:30000}") long idleTimeout,
                                        @Value("${spring.datasource.hikari.connection-timeout:30000}") long connectionTimeout,
                                        @Value("${spring.datasource.hikari.max-lifetime:1800000}") long maxLifetime) {
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setDriverClassName(driverClassName);
        dataSource.setJdbcUrl(url);
        dataSource.setUsername(username);
        dataSource.setPassword(password);
        // 连接池配置
        dataSource.setMaximumPoolSize(maximumPoolSize);
        dataSource.setMinimumIdle(minimumIdle);
        dataSource.setIdleTimeout(idleTimeout);
        dataSource.setConnectionTimeout(connectionTimeout);
        dataSource.setMaxLifetime(maxLifetime);
        dataSource.setPoolName("MainHikariPool");
        return dataSource;
    }

    @Primary
    @Bean("mysqlJdbcTemplate")
    public JdbcTemplate mysqlJdbcTemplate(@Qualifier("mysqlDataSource") DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }

    /**
     * Vector Store
     */
    @Bean
    public VectorStore vectorStore(@Qualifier("openAiEmbeddingModel") OpenAiEmbeddingModel openAiEmbeddingModel,
                                   @Qualifier("pgVectorJdbcTemplate") JdbcTemplate jdbcTemplate
                                   ) {

        return PgVectorStore.builder(jdbcTemplate, openAiEmbeddingModel)
                .vectorTableName("vector_store")
                .build();
    }
}
