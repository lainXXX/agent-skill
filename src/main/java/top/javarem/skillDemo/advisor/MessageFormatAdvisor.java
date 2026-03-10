package top.javarem.skillDemo.advisor;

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
public class MessageFormatAdvisor implements CallAdvisor, StreamAdvisor {

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        return chain.nextCall(fixOrder(request));
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        return chain.nextStream(fixOrder(request));
    }

    private ChatClientRequest fixOrder(ChatClientRequest request) {
        List<Message> messages = new ArrayList<>(request.prompt().getInstructions());

        // 1. 提取所有系统消息的内容
        String systemContent = messages.stream()
                .filter(m -> m.getMessageType() == MessageType.SYSTEM)
                .map(Message::getText)
                .collect(Collectors.joining("\n\n"));

        // 2. 移除所有位置的系统消息
        messages.removeIf(m -> m.getMessageType() == MessageType.SYSTEM);

        // 3. 将唯一的系统消息插入到第一位 (Index 0)
        if (!systemContent.isBlank()) {
            messages.add(0, new SystemMessage(systemContent));
        }

        return request.mutate()
                .prompt(new Prompt(messages, request.prompt().getOptions()))
                .build();
    }

    @Override public String getName() { return "MessageFormatAdvisor"; }
    
    @Override public int getOrder() { 
        // 必须是最高数值，确保它在最后运行，修正之前所有顾问产生的乱序
        return Ordered.LOWEST_PRECEDENCE; 
    }
}