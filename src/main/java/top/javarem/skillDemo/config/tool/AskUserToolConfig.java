package top.javarem.skillDemo.config.tool;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 向用户提问工具
 * 按照 Spring AI Tool 开发规范实现
 */
@Component
@Slf4j
public class AskUserToolConfig implements AgentTool{

    /**
     * 等待用户输入超时时间（秒）
     */
    private static final int INPUT_TIMEOUT_SECONDS = 60;

    /**
     * 向用户提问
     *
     * @param question 要向用户提出的问题
     * @return 用户的回答
     */
    @Tool(description = "向人类用户提问。当信息不足、需要确认高风险操作、或需要用户提供密码/验证码时调用此工具。调用后 Agent 会暂停等待用户回答。", returnDirect = true)
    public String askUser(
            @ToolParam(description = "你想向用户提出的具体问题或需要确认的事项。请清晰描述需要用户提供什么信息") String question) {

        // 1. 归一化输入
        String normalizedQuestion = question.replaceAll("`", "").trim();

        if (normalizedQuestion.isBlank()) {
            return "问题不能为空，请提供有效的问题内容。";
        }

        // 2. 打印提示信息
        printQuestion(normalizedQuestion);

        // 3. 尝试获取用户输入
        String answer = readUserInput();

        if (answer == null || answer.isBlank()) {
            return "⏱️ 等待用户输入超时或未收到有效回答。\n" +
                    "请确保在交互式终端中运行，或在 " + INPUT_TIMEOUT_SECONDS + " 秒内输入答案。";
        }

        // 4. 返回用户回答
        return "📝 用户的回答：\n" + answer;
    }

    /**
     * 打印问题提示
     */
    private void printQuestion(String question) {
        System.out.println();
        System.out.println("==================================================");
        System.out.println("🔔 [Agent 中断] 大模型需要人类协助:");
        System.out.println("==================================================");
        System.out.println();
        System.out.println("❓ 问题: " + question);
        System.out.println();
        System.out.println("==================================================");
        System.out.print("👉 请输入你的回答 (按回车提交): ");
        System.out.flush();
    }

    /**
     * 读取用户输入（带超时）
     */
    private String readUserInput() {
        AtomicReference<String> answerRef = new AtomicReference<>();
        Thread inputReader = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(System.in))) {
                String line = reader.readLine();
                answerRef.set(line);
            } catch (IOException e) {
                log.warn("读取用户输入失败", e);
            }
        });

        inputReader.setDaemon(true);
        inputReader.start();

        try {
            inputReader.join(INPUT_TIMEOUT_SECONDS * 1000L);
            return answerRef.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }
}
