package top.javarem.skillDemo.controller;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import top.javarem.skillDemo.config.ToolsManager;

import java.util.List;

/**
 * @Author: rem
 * @Date: 2026/03/09/22:36
 * @Description:
 */
@RestController
@RequestMapping("/chat")
@Slf4j
public class ChatController {

    @Resource
    private ChatClient openAiChatClient;

    @Resource
    private ToolsManager toolsManager;

    @PostMapping("/user/input")
    public String chat(String question) {

        try {
            List<String> allToolNames = toolsManager.getAllToolNames();
            String response = openAiChatClient.prompt()
                    .user(question)
                    .toolNames(allToolNames.toArray(new String[0]))
                    .advisors(spec -> spec.param("is_skip_skill", true))
                    .call()
                    .content();

            return response;

        } catch (Exception e) {
            log.error("LLM 调用失败，回退到向量分数最高的候选", e);
            return "抱歉，我无法生成答案。";
        }
    }

}
