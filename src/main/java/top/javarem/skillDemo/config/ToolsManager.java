package top.javarem.skillDemo.config;

import jakarta.annotation.PostConstruct;
import org.apache.catalina.core.ApplicationContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.annotation.Description;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.stereotype.Component;
import org.springframework.util.ReflectionUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

@Component
public class ToolsManager implements BeanPostProcessor {

    private final ConfigurableListableBeanFactory beanFactory;
    public ToolsManager(ConfigurableListableBeanFactory beanFactory) {

        this.beanFactory = beanFactory;
    }

    private final List<String> allToolNames = new ArrayList<>();

    public List<String> getAllToolNames() {
        return allToolNames;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        // 1. 处理 @Bean("Write") 形式定义的 Function 工具
        if (isFunctionInterface(bean)) {
            // 注意：对于 @Bean 定义的工具，@Description 通常标注在配置类的方法上
            // 实例类本身可能没有注解，所以需要从 BeanFactory 中查找该 Bean 上的注解
            Description description = beanFactory.findAnnotationOnBean(beanName, Description.class);
            if (description != null) {
                // 此时的 beanName 就是你定义的 "Write"
                allToolNames.add(beanName);
            }
        }

        // 2. 处理类方法中通过 @Tool 标注的工具
        ReflectionUtils.doWithMethods(bean.getClass(), method -> {
            Tool toolAnnotation = AnnotationUtils.findAnnotation(method, Tool.class);
            if (toolAnnotation != null) {
                // 优先取 @Tool(name="xxx")，否则取方法名
                String name = toolAnnotation.name().isEmpty() ? method.getName() : toolAnnotation.name();
                allToolNames.add(name);
            }
        });

        return bean;
    }

    private boolean isFunctionInterface(Object bean) {
        return bean instanceof Function ||
                bean instanceof Supplier ||
                bean instanceof Consumer ||
                bean instanceof BiFunction;
    }
}