package top.javarem.skillDemo.advisor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.*;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 专门修复 MiniMax/智谱等模型的消息顺序问题
 */
@Component
@Slf4j
public class MessageFormatAdvisor implements CallAdvisor, StreamAdvisor {

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        log.info("🚀 [MessageFormatAdvisor] 正在优化消息顺序...");
        return chain.nextCall(fixOrder(request));
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        log.info("🚀 [MessageFormatAdvisor] 正在优化流式消息顺序...");
        return chain.nextStream(fixOrder(request));
    }

    private ChatClientRequest fixOrder(ChatClientRequest request) {
        List<Message> originalMessages = new ArrayList<>(request.prompt().getInstructions());

        // 1. 提取所有 System 内容
        String combinedSystemText = originalMessages.stream()
                .filter(m -> m.getMessageType() == MessageType.SYSTEM)
                .map(Message::getText)
                .collect(Collectors.joining("\n\n"));

        // 2. 过滤掉所有 System 消息
        List<Message> nonSystemMessages = originalMessages.stream()
                .filter(m -> m.getMessageType() != MessageType.SYSTEM)
                .collect(Collectors.toCollection(ArrayList::new));

        // 3. 构建新列表
        List<Message> finalMessages = new ArrayList<>();
        if (!combinedSystemText.isBlank()) {
            // 方案：将系统指令合并到列表的第一条 User 消息中（MiniMax 最喜欢的格式）
            // 如果你非要用 System 角色，就把下面改回 finalMessages.add(new SystemMessage(...))
            log.info("检测到系统指令，正在将其合并到消息首位");
            finalMessages.add(new SystemMessage(combinedSystemText));
        }
        finalMessages.addAll(nonSystemMessages);

        return request.mutate()
                .prompt(new Prompt(finalMessages, request.prompt().getOptions()))
                .build();
    }

    @Override public String getName() { return "MessageFormatAdvisor"; }
    @Override public int getOrder() { return 10000; }
}