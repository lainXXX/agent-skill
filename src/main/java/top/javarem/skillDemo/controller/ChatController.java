package top.javarem.skillDemo.controller;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import top.javarem.skillDemo.config.tool.ToolRegistry;
import top.javarem.skillDemo.config.tool.ToolsManager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

//    @Resource
//    private ToolsManager toolsManager;

    @Resource
    private ToolRegistry registry;

    @PostMapping("/user/input")
    public String chat(String question, String sessionId) {

        try {
//            List<String> allToolNames = toolsManager.getAllToolNames();
            String[] allToolNames = registry.getAllNames();
            String response = openAiChatClient.prompt()
                    .user(question)
                    .toolNames(allToolNames)
                    // 传递参数给已有的 advisors（不会覆盖 AiConfig 中的配置）
                    .advisors(spec -> spec
                            .param(ChatMemory.CONVERSATION_ID, sessionId)
                            .param("is_skip_skill", false))
                    .call()
                    .content();

            return response;

        } catch (Exception e) {
            log.error("LLM 调用失败，回退到向量分数最高的候选", e);
            return "抱歉，我无法生成答案。";
        }
    }

}
