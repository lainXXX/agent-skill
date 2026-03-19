package top.javarem.skillDemo.service.rag;

import com.alibaba.fastjson.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import top.javarem.skillDemo.model.rag.EtlProcessReport;

import java.io.IOException;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

/**
 * 高级RAG ETL服务 - 基于Spring AI Document的母子嵌套递归分块
 *
 * 核心设计：
 * 1. 使用 RecursiveTextSplitter 的 Document 方法
 * 2. 多线程优化：并行处理多个文件
 * 3. 内存管理：分批提交向量库
 * 4. 母子块关联：通过parent_id维护关系
 */
@Slf4j
@Service
public class AdvancedRagEtlService {

    private static final int BATCH_SIZE = 100;
    private static final String DEFAULT_RESOURCE_PATH = "classpath:elt_test/*";

    private final VectorStore vectorStore;
    private final ResourcePatternResolver resourcePatternResolver;
    private final RecursiveTextSplitter splitter;
    private final TokenCounter tokenCounter;
    private final ExecutorService executorService;
    private final CustomDocxReader customDocxReader;
    private final JdbcTemplate mysqlJdbcTemplate;   // MySQL: 文件表 + 母块表
    private final JdbcTemplate pgVectorJdbcTemplate; // PostgreSQL: 向量存储
    private final ObjectMapper objectMapper;
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    public AdvancedRagEtlService(VectorStore vectorStore,
                                 ResourcePatternResolver resourcePatternResolver,
                                 RecursiveTextSplitter splitter,
                                 TokenCounter tokenCounter, CustomDocxReader customDocxReader,
                                 JdbcTemplate mysqlJdbcTemplate,
                                 NamedParameterJdbcTemplate namedParameterJdbcTemplate,
                                 @Qualifier("pgVectorJdbcTemplate") JdbcTemplate pgVectorJdbcTemplate, ObjectMapper objectMapper) throws SQLException {
        this.vectorStore = vectorStore;
        this.resourcePatternResolver = resourcePatternResolver;
        this.splitter = splitter;
        this.tokenCounter = tokenCounter;
        this.customDocxReader = customDocxReader;
        this.mysqlJdbcTemplate = mysqlJdbcTemplate;
        this.pgVectorJdbcTemplate = pgVectorJdbcTemplate;
        this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
        this.objectMapper = objectMapper;

        int threadCount = Runtime.getRuntime().availableProcessors();
        this.executorService = Executors.newFixedThreadPool(Math.min(threadCount, 4));
        log.info("当前查询的库 URL: {}", mysqlJdbcTemplate.getDataSource().getConnection().getMetaData().getURL());
    }

    /**
     * 解析单个文档 - 返回Document列表
     */
    private DocumentParseResult parseDocument(Resource resource, String filename) {
        try {
            log.info("Parsing document: {}", filename);
            // 1. 智能路由提取文档内容 (Extract)
            List<Document> documents = extractContentByFormat(resource, filename);

            if (documents.isEmpty()) {
                log.warn("No content extracted from: {}", filename);
                return null;
            }

            StringBuilder fullText = new StringBuilder();
            for (Document doc : documents) {
                fullText.append(doc.getText()).append("\n");
            }

            String text = fullText.toString();
            int totalTokens = tokenCounter.count(text);

            log.info("Extracted {} chars, {} tokens from {}", text.length(), totalTokens, filename);

            // 使用 splitter 直接生成母块 Document
            List<Document> parentDocs = splitter.splitToDocuments(text, filename);

            // 为每个母块生成子块 Document
            List<Document> allChildDocs = new ArrayList<>();
            int parentCount = 0;

            for (Document parentDoc : parentDocs) {
                String parentId = parentDoc.getId();
                String parentContent = parentDoc.getText();

                // 生成子块
                List<Document> childDocs = splitter.splitToChildDocuments(parentContent, filename, parentId);
                allChildDocs.addAll(childDocs);
                parentCount++;
            }

            log.info("Generated {} parent docs, {} child docs from {}",
                    parentCount, allChildDocs.size(), filename);

            return new DocumentParseResult(filename, parentDocs, allChildDocs, totalTokens);

        } catch (Exception e) {
            log.error("Failed to parse document {}: {}", filename, e.getMessage(), e);
            return null;
        }
    }

    /**
     * 处理指定目录下的所有文件
     * @param resourcePath 文件路径模式
     * @param kbId 知识库ID (可选，用于关联文件)
     * @return 处理报告
     */
    public EtlProcessReport processDirectory(String resourcePath, String kbId) throws IOException {
        long startTime = System.currentTimeMillis();

        // 1. 初始化文件记录 (每个文件一个记录)
        Long fileId = null;
        if (kbId != null) {
            String filename = extractFilename(resourcePath);
            fileId = initFileRecord(kbId, filename);
            updateFileStatus(fileId, "processing", null); // 更新状态为处理中
        } else {
            kbId = "default";
        }

        String pattern = resourcePath != null && !resourcePath.isEmpty()
                ? resourcePath
                : DEFAULT_RESOURCE_PATH;

        Resource[] resources = resourcePatternResolver.getResources(pattern);
        log.info("Found {} files to process", resources.length);

        List<Future<DocumentParseResult>> futures = new ArrayList<>();

        for (Resource resource : resources) {
            if (!resource.exists() || !resource.isReadable()) {
                log.warn("Skipping unreadable resource: {}", resource);
                continue;
            }

            String filename = resource.getFilename();
            if (filename == null || filename.startsWith(".")) {
                continue;
            }

            futures.add(executorService.submit(() -> parseDocument(resource, filename)));
        }

        List<Document> allChildDocs = new ArrayList<>();
        List<Document> allParentDocs = new ArrayList<>();
        int processedFileCount = 0;
        long totalTokens = 0;

        for (Future<DocumentParseResult> future : futures) {
            try {
                DocumentParseResult result = future.get(30, TimeUnit.SECONDS);
                if (result != null) {
                    // 为母块添加 kbId 元数据
                    for (Document parent : result.parentDocs) {
                        parent.getMetadata().put("kbId", kbId);
                        parent.getMetadata().put("fileId", fileId);
                    }
                    // 为子块添加 kbId 元数据
                    for (Document child : result.childDocs) {
                        child.getMetadata().put("kbId", kbId);
                        child.getMetadata().put("fileId", fileId);
                    }

                    allParentDocs.addAll(result.parentDocs);
                    allChildDocs.addAll(result.childDocs);
                    processedFileCount++;
                    totalTokens += result.totalTokens;
                    log.info("File {} processed: {} parent docs, {} child docs",
                            result.filename, result.parentDocs.size(), result.childDocs.size());
                }
            } catch (Exception e) {
                log.error("Failed to process document: {}", e.getMessage());
                // 更新文件状态为失败
                if (fileId != null) {
                    updateFileStatus(fileId, "failed", null);
                }
            }
        }

        try {
            // 2. 存储子块到向量库 (带 kbId 元数据)
            storeToVectorStore(allChildDocs);

            // 3. 存储母块到数据库
            if (fileId != null) {
                batchSaveParents(allParentDocs, fileId);
            }

            // 4. 更新文件状态为完成
            if (fileId != null) {
                updateFileStatus(fileId, "done", allParentDocs.size());
            }
        } catch (Exception e) {
            log.error("Failed to store documents: {}", e.getMessage());
            if (fileId != null) {
                updateFileStatus(fileId, "failed", null);
            }
            throw e;
        }

        long processTime = System.currentTimeMillis() - startTime;
        int parentCount = allParentDocs.size();
        int childCount = allChildDocs.size();

        double avgParentTokens = parentCount > 0 ? (double) totalTokens / parentCount : 0;
        double avgChildTokens = childCount > 0 ? (double) totalTokens / childCount : 0;

        printDocumentPreview(allParentDocs, allChildDocs);

        return new EtlProcessReport(
                processedFileCount,
                parentCount,
                childCount,
                avgParentTokens,
                avgChildTokens,
                totalTokens,
                processTime
        );
    }

    /**
     * 从路径中提取文件名
     */
    private String extractFilename(String resourcePath) {
        if (resourcePath == null) return "unknown";
        int lastSlash = resourcePath.lastIndexOf('/');
        int lastBackslash = resourcePath.lastIndexOf('\\');
        int lastIndex = Math.max(lastSlash, lastBackslash);
        return lastIndex >= 0 ? resourcePath.substring(lastIndex + 1) : resourcePath;
    }

    /**
     * 存储到向量库 (分批提交，内存优化)
     */
    private void storeToVectorStore(List<Document> documents) {
        List<Document> batch = new ArrayList<>();

        for (Document doc : documents) {
            batch.add(doc);

            if (batch.size() >= BATCH_SIZE) {
                vectorStore.accept(batch);
                log.debug("Submitted batch of {} documents to vector store", batch.size());
                batch.clear();
            }
        }

        if (!batch.isEmpty()) {
            vectorStore.accept(batch);
            log.debug("Submitted final batch of {} documents to vector store", batch.size());
        }

        log.info("All {} documents stored to vector store", documents.size());
    }

    /**
     * 打印文档预览
     */
    private void printDocumentPreview(List<Document> parentDocs, List<Document> childDocs) {
        log.info("========== Document 预览 ==========");

        int displayCount = Math.min(3, parentDocs.size());
        for (int i = 0; i < displayCount; i++) {
            Document parent = parentDocs.get(i);
            log.info("--- 母块 {} ---", i + 1);
            log.info("ID: {}", parent.getId());
            log.info("内容预览: {}", truncate(parent.getText(), 200));
        }

        if (parentDocs.size() > displayCount) {
            log.info("... 还有 {} 个母块未展示", parentDocs.size() - displayCount);
        }

        log.info("===================================");
    }

    /**
     * 截断字符串
     */
    private String truncate(String text, int maxLength) {
        if (text == null) return "";
        if (text.length() <= maxLength) return text;
        return text.substring(0, maxLength) + "...";
    }

    /**
     * 处理单个上传文件
     * @param file 上传的文件
     * @param kbId 知识库ID
     * @return 处理报告
     */
    public EtlProcessReport processFile(MultipartFile file, String kbId) throws IOException {
        long startTime = System.currentTimeMillis();

        String filename = file.getOriginalFilename();

        // 1. 初始化文件记录
        Long fileId = initFileRecord(kbId, filename);
        updateFileStatus(fileId, "processing", null);

        Resource resource = file.getResource();

        try {
            DocumentParseResult result = parseDocument(resource, filename);

            if (result == null) {
                updateFileStatus(fileId, "failed", null);
                return new EtlProcessReport(0, 0, 0, 0, 0, 0, 0);
            }

            // 添加 kbId 和 fileId 元数据
            for (Document parent : result.parentDocs) {
                parent.getMetadata().put("kbId", kbId);
                parent.getMetadata().put("fileId", fileId);
            }
            for (Document child : result.childDocs) {
                child.getMetadata().put("fileId", fileId);
            }

            // 2. 存储子块到向量库
            storeToVectorStore(result.childDocs);

            // 3. 存储母块到数据库
            batchSaveParents(result.parentDocs, fileId);

            // 4. 更新文件状态
            updateFileStatus(fileId, "done", result.parentDocs.size());

            long processTime = System.currentTimeMillis() - startTime;

            return new EtlProcessReport(
                    1,
                    result.parentDocs.size(),
                    result.childDocs.size(),
                    result.parentDocs.size() > 0 ? (double) result.totalTokens / result.parentDocs.size() : 0,
                    result.childDocs.size() > 0 ? (double) result.totalTokens / result.childDocs.size() : 0,
                    result.totalTokens,
                    processTime
            );

        } catch (Exception e) {
            log.error("处理文件失败: {}", e.getMessage());
            updateFileStatus(fileId, "failed", null);
            throw e;
        }
    }

    /**
     * 根据文件后缀，将提取任务路由给最合适的阅读器
     */
    private List<Document> extractContentByFormat(Resource resource, String filename) {
        String lowerCaseName = filename.toLowerCase();

        try {
            // 路由 A: Word 文档 (包含 .doc 和 .docx)
            if (lowerCaseName.endsWith(".doc") || lowerCaseName.endsWith(".docx")) {
                log.info("路由 -> 使用 CustomDocxReader 处理 Word 文档");
                // CustomDocxReader 内部已经通过 FileMagic 处理了 .doc 和 .docx 的兼容，
                // 并且能完美将表格转为 Markdown，并预留了图片 OCR 接口。
                return customDocxReader.read(resource);
            }

            // 预留路由 B: PPT 文档 (待你未来实现 CustomPptxReader 时解开注释)
            /*
            else if (lowerCaseName.endsWith(".ppt") || lowerCaseName.endsWith(".pptx")) {
                log.info("路由 -> 使用 CustomPptxReader 处理演示文稿");
                return customPptxReader.read(resource);
            }
            */

            // 路由 C: 默认兜底方案 (PDF, TXT, HTML 等)
            else {
                log.info("路由 -> 使用 Spring AI 默认 TikaDocumentReader 处理通用格式");
                // 注意：Spring AI 1.0 的 TikaDocumentReader 返回的直接是 List<Document>
                TikaDocumentReader reader = new TikaDocumentReader(resource);
                return reader.get(); // 根据你提供的源码，调用的是 get() 方法
            }
        } catch (Exception e) {
            log.error("提取器在读取流时发生异常: {}", e.getMessage());
            throw new RuntimeException("文档流提取失败", e);
        }
    }

    /**
     * 初始化文件记录 (上传时调用)
     * 返回 fileId 供后续使用
     */
    public Long initFileRecord(String kbId, String filename) {
        String sql = "INSERT INTO kb_file (kb_id, filename, status, total_chunks) VALUES (?, ?, 'pending', 0)";
        mysqlJdbcTemplate.update(sql, kbId, filename);

        // 获取刚插入的ID
        Long fileId = mysqlJdbcTemplate.queryForObject(
                "SELECT LAST_INSERT_ID()", Long.class);

        log.info("初始化文件记录: fileId={}, kbId={}, filename={}", fileId, kbId, filename);
        return fileId;
    }

    /**
     * 更新文件状态
     */
    public void updateFileStatus(Long fileId, String status, Integer totalChunks) {
        String sql = "UPDATE kb_file SET status = ?, total_chunks = ? WHERE id = ?";
        mysqlJdbcTemplate.update(sql, status, totalChunks, fileId);
        log.info("更新文件状态: fileId={}, status={}, total_chunks={}", fileId, status, totalChunks);
    }

    /**
     * 批量存储母块到数据库
     */
    public void batchSaveParents(List<Document> parentDocs, Long fileId) {
        if (parentDocs.isEmpty()) return;

        // 1. PostgreSQL 语法：使用 ON CONFLICT (id)
        // 2. 必须显式将第三个参数转换为 ::jsonb
        String sql = """
            INSERT INTO rag_parent_chunks (id, file_id, content, metadata, chunk_index, token_count) 
            VALUES (?, ?, ?, ?::jsonb, ?, ?) 
            ON CONFLICT (id) DO UPDATE SET 
                content = EXCLUDED.content, 
                metadata = EXCLUDED.metadata,
                chunk_index = EXCLUDED.chunk_index,
                token_count = EXCLUDED.token_count
            """;

        // 将 Document 列表转换为 batchUpdate 所需的参数列表
        List<Object[]> batchArgs = parentDocs.stream()
                .map(doc -> {
                    // 安全获取 metadata 中的数值
                    int chunkIndex = (int) doc.getMetadata().getOrDefault("chunkIndex", 0);
                    // 确保获取 token_count (注意如果你的 doc 中没存，需要处理一下)
                    int tokenCount = (int) doc.getMetadata().getOrDefault("token_count", 0);

                    return new Object[]{
                            doc.getId(),
                            fileId,
                            doc.getText(),
                            serialize(doc.getMetadata()), // 这里确保你的 serialize 方法返回的是 JSON 字符串
                            chunkIndex,
                            tokenCount
                    };
                })
                .toList();

        pgVectorJdbcTemplate.batchUpdate(sql, batchArgs);
        log.info("批量存储 {} 个母块到 PostgreSQL, fileId={}", parentDocs.size(), fileId);
    }

    /**
     * 根据 fileId 查询所有母块
     */
    public List<Document> getParentChunksByFileId(Long fileId) {
        String sql = "SELECT id, content, metadata, chunk_index, token_count FROM rag_parent_chunks WHERE file_id = ? ORDER BY chunk_index";
        return mysqlJdbcTemplate.query(sql, (rs, rowNum) -> {
            String id = rs.getString("id");
            String content = rs.getString("content");
            String metadataJson = rs.getString("metadata");
            int chunkIndex = rs.getInt("chunk_index");
            int tokenCount = rs.getInt("token_count");

            Map<String, Object> metadata = parseJson(metadataJson);
            metadata.put("chunkIndex", chunkIndex);
            metadata.put("token_count", tokenCount);
            metadata.put("file_id", fileId);

            return new Document(id, content, metadata);
        }, fileId);
    }

    public List<Document> getParentChunksByKbId(String kbId) {
        // 建议：如果表名在 schema 内部，请使用 "rag"."rag_parent_chunks"
        String sql = """
            SELECT c.id, c.content, c.metadata, c.chunk_index, c.token_count, f.kb_id 
            FROM rag_parent_chunks c 
            JOIN kb_file f ON c.file_id = f.id 
            WHERE f.kb_id = ? 
            ORDER BY f.id, c.chunk_index
            """;

        // 使用 pgVectorJdbcTemplate
        return pgVectorJdbcTemplate.query(sql, (rs, rowNum) -> {
            String id = rs.getString("id");
            String content = rs.getString("content");

            // PostgreSQL 中 JSONB 读取为 String 即可，JDBC 驱动会自动转换
            String metadataJson = rs.getString("metadata");
            int chunkIndex = rs.getInt("chunk_index");
            int tokenCount = rs.getInt("token_count");

            // 使用 ObjectMapper 安全解析
            Map<String, Object> metadata = safeParseJson(metadataJson);

            // 覆盖或合并元数据
            metadata.put("chunkIndex", chunkIndex);
            metadata.put("token_count", tokenCount);
            metadata.put("kb_id", kbId);

            return new Document(id, content, metadata);
        }, kbId);
    }

    /**
     * 安全解析 JSON 字符串
     */
    private Map<String, Object> safeParseJson(String json) {
        try {
            if (json == null || json.isEmpty()) return new HashMap<>();

            return objectMapper.readValue(json, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>(){});

        } catch (Exception e) {
            log.warn("Metadata JSON 解析失败: {}", json, e);
            return new HashMap<>();
        }
    }

    private Map<String, Object> parseJson(String json) {
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (Exception e) {
            return new HashMap<>();
        }
    }

    // 提取一个简单的 JSON 序列化辅助方法
    private String serialize(Object obj) {
        try { return objectMapper.writeValueAsString(obj); }
        catch (Exception e) { return "{}"; }
    }

    /**
     * 检索并按得分排序的母块上下文
     * @param query 查询文本
     * @param topK 返回topK个最相关的母块
     * @return 拼接的母块内容
     */
    public String retrieveContext(String query, int topK) {
        return retrieveContext(query, topK, null);
    }

    /**
     * 检索并按得分排序的母块上下文 (支持 kbId 过滤)
     */
    public String retrieveContext(String query, int topK, String kbId) {
        // 1. 向量搜索
        SearchRequest searchRequest = SearchRequest.builder()
                .query(query)
                .topK(topK)
                .filterExpression(kbId != null && !kbId.isEmpty() ? "kbId == '" + kbId + "'" : null)
                .build();

        List<Document> childDocs = vectorStore.similaritySearch(searchRequest);

        // 2. 聚合 ParentId，取每个父块对应的最高相似度分数
        Map<String, Double> parentScoreMap = childDocs.stream()
                .filter(doc -> doc.getMetadata().get("parentId") != null)
                .collect(Collectors.toMap(
                        doc -> (String) doc.getMetadata().get("parentId"),
                        Document::getScore,
                        Math::max // 取最高分
                ));

        if (parentScoreMap.isEmpty()) return "未找到相关上下文";

        // 3. 批量查询母块 (使用 NamedParameterJdbcTemplate 更安全)
        // 假设你把 pgVectorJdbcTemplate 声明为了 NamedParameterJdbcTemplate 类型
        String sql = "SELECT id, content FROM rag_parent_chunks WHERE id IN (:ids)";

        // 查询结果 Map: ID -> Row
        List<Map<String, Object>> rows = namedParameterJdbcTemplate.queryForList(sql, Map.of("ids", parentScoreMap.keySet()));

        // 4. 重排母块：核心优化
        // 先把 rows 转成 Map，避免在 sorted 中多次 get
        Map<String, String> idToContentMap = rows.stream()
                .collect(Collectors.toMap(
                        row -> (String) row.get("id"),
                        row -> (String) row.get("content")
                ));

        return parentScoreMap.entrySet().stream()
                // 过滤掉数据库中可能缺失的记录 (防御性)
                .filter(entry -> idToContentMap.containsKey(entry.getKey()))
                // 按分数降序
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                // 提取内容
                .map(entry -> idToContentMap.get(entry.getKey()))
                .collect(Collectors.joining("\n\n---\n\n"));
    }
    /**
     * 解析结果内部类
     */
    private static class DocumentParseResult {
        String filename;
        List<Document> parentDocs;
        List<Document> childDocs;
        int totalTokens;

        DocumentParseResult(String filename, List<Document> parentDocs,
                           List<Document> childDocs, int totalTokens) {
            this.filename = filename;
            this.parentDocs = parentDocs;
            this.childDocs = childDocs;
            this.totalTokens = totalTokens;
        }
    }


}
