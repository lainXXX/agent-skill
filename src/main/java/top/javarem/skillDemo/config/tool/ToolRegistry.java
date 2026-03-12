package top.javarem.skillDemo.config.tool;

import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class ToolRegistry {
    private final List<String> allToolNames = new ArrayList<>();
    private final List<ToolCallback> allCallbacks = new ArrayList<>();
    // 启动时自动收集所有实现了 AgentTool 接口的工具名
    public ToolRegistry(List<AgentTool> agentTools) {
        for (AgentTool toolBean : agentTools) {
            ToolCallback[] callbacks = ToolCallbacks.from(toolBean);
            for (ToolCallback cb : callbacks) {
                allToolNames.add(cb.getToolDefinition().name());
                allCallbacks.add(cb);
            }
        }
    }

    public String[] getAllNames() {
        return allToolNames.toArray(new String[0]);
    }
}