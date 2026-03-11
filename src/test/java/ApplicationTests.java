import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import top.javarem.skillDemo.Application;
import top.javarem.skillDemo.advisor.MessageFormatAdvisor;
import top.javarem.skillDemo.advisor.SkillActivationAdvisor;
import top.javarem.skillDemo.config.skill.SkillInitializer;
import top.javarem.skillDemo.controller.ChatController;

import java.util.List;
import java.util.Map;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;


@SpringBootTest(classes = Application.class)
@Slf4j
class ApplicationTests {

    @Autowired
    private ChatClient openAiChatClient;

    @Autowired
    private SkillInitializer skillInitializer;

    @Autowired
    private ChatController chatController;


    @Test
    public void testChatClient() {
        String message = "你是谁";

        String content = openAiChatClient.prompt()
                .user(message)
                .call()
                .content();

        log.info("content: {}", content);
        assertNotNull(content);
    }

    @Test
    public void testChatController() {
        String message = """
                使用writing-skill帮我创建一个文档同步的新技能 用于指导Claude写注释、README、更新文档。确保代码逻辑的变更会同步反映在 CLAUDE.md 或项目文档中。
                """;
        String response = chatController.chat(message, "test");
        log.info("Chat response: {}", response);
        assertNotNull(response);
    }


}
