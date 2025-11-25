package site.kuril.domain.rag.service.splitter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 行级切片器
 * 按行切割文档，适用于日志、对话记录、表格数据等
 * 
 * @author Kuril
 */
@Slf4j
@Component
public class LineSplitter implements IDocumentSplitter {

    // 每个切片包含的行数
    private static final int LINES_PER_CHUNK = 50;

    // 最大切片长度（字符数）
    private static final int MAX_CHUNK_LENGTH = 2000;

    @Override
    public List<Document> split(List<Document> documents) {
        log.info("使用行级切片器处理文档，文档数量: {}", documents.size());
        
        List<Document> result = new ArrayList<>();
        
        for (Document doc : documents) {
            String content = doc.getText();
            
            // 按行分割
            String[] lines = content.split("\n");
            
            StringBuilder currentChunk = new StringBuilder();
            int lineCount = 0;
            
            for (String line : lines) {
                line = line.trim();
                
                // 跳过空行（可选：如果需要保留空行，去掉这个判断）
                if (line.isEmpty()) {
                    continue;
                }
                
                // 添加行到当前切片
                if (currentChunk.length() > 0) {
                    currentChunk.append("\n");
                }
                currentChunk.append(line);
                lineCount++;
                
                // 如果达到行数或长度限制，创建切片
                if (lineCount >= LINES_PER_CHUNK || currentChunk.length() >= MAX_CHUNK_LENGTH) {
                    result.add(createDocument(currentChunk.toString(), doc));
                    currentChunk = new StringBuilder();
                    lineCount = 0;
                }
            }
            
            // 处理剩余内容
            if (currentChunk.length() > 0) {
                result.add(createDocument(currentChunk.toString(), doc));
            }
        }
        
        log.info("行级切片完成，切片数量: {}", result.size());
        return result;
    }

    /**
     * 创建新的文档片段，保留原始文档的元数据
     */
    private Document createDocument(String content, Document originalDoc) {
        Document newDoc = new Document(content);
        newDoc.getMetadata().putAll(originalDoc.getMetadata());
        return newDoc;
    }

    @Override
    public String getType() {
        return "LINE";
    }
}
