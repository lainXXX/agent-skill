package top.javarem.skillDemo.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternUtils;
import org.springframework.stereotype.Service;
import org.yaml.snakeyaml.Yaml;
import top.javarem.skillDemo.model.SkillMetadata;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import jakarta.annotation.PostConstruct;

/**
 * Skill 发现服务
 * 负责扫描 skills 目录、解析 YAML 元数据并存储到向量库
 */
@Slf4j
@Service
public class SkillDiscoveryService {

    private final ResourcePatternResolver resourcePatternResolver;
    private final VectorStore vectorStore;
    private final Yaml yaml;

    @Value("${skill.discovery.path:classpath:/skills/**/SKILL.md}")
    private String skillPathPattern;

    @Value("${skill.discovery.enabled:true}")
    private boolean enabled;

    public SkillDiscoveryService(ResourceLoader resourceLoader, VectorStore vectorStore) {
        this.resourcePatternResolver = ResourcePatternUtils.getResourcePatternResolver(resourceLoader);
        this.vectorStore = vectorStore;
        this.yaml = new Yaml();
    }

    /**
     * 启动时扫描并加载 skills（幂等操作）
     */
    @PostConstruct
    public void discoverSkills() {
        if (!enabled) {
            log.info("Skill discovery is disabled");
            return;
        }

        log.info("Starting skill discovery from path: {}", skillPathPattern);
        try {
            Resource[] resources = resourcePatternResolver.getResources(skillPathPattern);
            log.info("Found {} skill files", resources.length);

            List<Document> documents = new ArrayList<>();

            for (Resource resource : resources) {
                try {
                    SkillMetadata metadata = parseSkillMetadata(resource);
                    if (metadata != null) {
                        // 创建文档，description 用于向量检索
                        Document doc = new Document(
                                metadata.getDescription(),
                                Map.of(
                                        "skillName", metadata.getName(),
                                        "filePath", metadata.getFilePath(),
                                        "type", "skill"
                                )
                        );
                        documents.add(doc);
                        log.info("Discovered skill: {} from {}", metadata.getName(), metadata.getFilePath());
                    }
                } catch (Exception e) {
                    log.warn("Failed to parse skill file: {}", resource.getURL(), e);
                }
            }

            if (!documents.isEmpty()) {
                // 先删除已存在的 skills 文档，确保幂等性
                deleteExistingSkills();
                // 添加新的 skills
                vectorStore.add(documents);
                log.info("Successfully loaded {} skills into vector store", documents.size());
            }

        } catch (Exception e) {
            log.error("Failed to discover skills", e);
        }
    }

    /**
     * 删除已存在的 skills 文档，确保幂等性
     */
    private void deleteExistingSkills() {
        try {
            // 使用通配符查询所有文档
            SearchRequest searchRequest = SearchRequest.builder()
                    .filterExpression("type == 'skill'")
                    .build();

            List<Document> existingDocs = vectorStore.similaritySearch(searchRequest);

            if (!existingDocs.isEmpty()) {
                // 过滤出带有 skillName 元数据的文档并提取 ID
                List<String> skillDocIds = existingDocs.stream()
                        .filter(doc -> doc.getMetadata().containsKey("skillName"))
                        .map(Document::getId)
                        .toList();

                if (!skillDocIds.isEmpty()) {
                    vectorStore.delete(skillDocIds);
                    log.info("Deleted {} existing skill documents from vector store", skillDocIds.size());
                }
            }
        } catch (Exception e) {
            log.warn("Failed to delete existing skills, proceeding with add anyway: {}", e.getMessage());
        }
    }

    /**
     * 解析 SKILL.md 文件，提取 YAML 前置元数据
     */
    private SkillMetadata parseSkillMetadata(Resource resource) {
        try {
            String content = new BufferedReader(
                    new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))
                    .lines()
                    .collect(Collectors.joining("\n"));

            // 提取 --- 包裹的 YAML 内容
            String yamlContent = extractYamlFrontMatter(content);
            if (yamlContent == null || yamlContent.isBlank()) {
                log.warn("No YAML front matter found in: {}", resource.getFilename());
                return null;
            }

            // 解析 YAML
            Map<String, String> data = yaml.load(yamlContent);
            if (data == null || !data.containsKey("name")) {
                log.warn("Invalid skill metadata, missing 'name' field: {}", resource.getFilename());
                return null;
            }

            String filePath = resource.getURL().getPath();

            return SkillMetadata.builder()
                    .name(data.get("name"))
                    .description(data.get("description"))
                    .filePath(filePath)
                    .build();

        } catch (Exception e) {
            log.error("Error parsing skill metadata from: {}", resource.getFilename(), e);
            return null;
        }
    }

    /**
     * 提取 YAML 前置元数据
     * 格式: --- 内容 ---
     */
    private String extractYamlFrontMatter(String content) {
        String trimmed = content.trim();
        if (!trimmed.startsWith("---")) {
            return null;
        }

        int endIndex = trimmed.indexOf("---", 3);
        if (endIndex == -1) {
            return null;
        }

        return trimmed.substring(3, endIndex).trim();
    }
}
