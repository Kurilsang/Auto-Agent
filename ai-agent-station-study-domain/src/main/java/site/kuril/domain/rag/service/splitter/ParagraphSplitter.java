package site.kuril.domain.rag.service.splitter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 段落切片器
 * 按段落边界切割文档，适用于文章、技术文档等
 * 
 * @author Kuril
 */
@Slf4j
@Component
public class ParagraphSplitter implements IDocumentSplitter {

    // 段落分隔符正则：连续的换行符
    private static final Pattern PARAGRAPH_PATTERN = Pattern.compile("\n{2,}");

    // 最小段落长度（字符数）
    private static final int MIN_PARAGRAPH_LENGTH = 50;

    // 最大段落长度（字符数）
    private static final int MAX_PARAGRAPH_LENGTH = 2000;

    @Override
    public List<Document> split(List<Document> documents) {
        log.info("使用段落切片器处理文档，文档数量: {}", documents.size());
        
        List<Document> result = new ArrayList<>();
        
        for (Document doc : documents) {
            String content = doc.getText();
            
            // 按段落分割
            String[] paragraphs = PARAGRAPH_PATTERN.split(content);
            
            StringBuilder currentChunk = new StringBuilder();
            
            for (String paragraph : paragraphs) {
                paragraph = paragraph.trim();
                
                if (paragraph.isEmpty()) {
                    continue;
                }
                
                // 如果单个段落过长，需要进一步切分
                if (paragraph.length() > MAX_PARAGRAPH_LENGTH) {
                    // 保存当前累积的内容
                    if (currentChunk.length() > 0) {
                        result.add(createDocument(currentChunk.toString(), doc));
                        currentChunk = new StringBuilder();
                    }
                    
                    // 对超长段落进行切分
                    List<String> subParagraphs = splitLongParagraph(paragraph);
                    for (String subPara : subParagraphs) {
                        result.add(createDocument(subPara, doc));
                    }
                    continue;
                }
                
                // 累积段落
                if (currentChunk.length() > 0) {
                    currentChunk.append("\n\n");
                }
                currentChunk.append(paragraph);
                
                // 如果累积的内容达到合适的长度，创建一个文档片段
                if (currentChunk.length() >= MIN_PARAGRAPH_LENGTH) {
                    result.add(createDocument(currentChunk.toString(), doc));
                    currentChunk = new StringBuilder();
                }
            }
            
            // 处理剩余内容
            if (currentChunk.length() > 0) {
                result.add(createDocument(currentChunk.toString(), doc));
            }
        }
        
        log.info("段落切片完成，切片数量: {}", result.size());
        return result;
    }

    /**
     * 切分超长段落
     */
    private List<String> splitLongParagraph(String paragraph) {
        List<String> result = new ArrayList<>();
        int start = 0;
        
        while (start < paragraph.length()) {
            int end = Math.min(start + MAX_PARAGRAPH_LENGTH, paragraph.length());
            
            // 尝试在句号、问号、感叹号处切分
            if (end < paragraph.length()) {
                int lastPeriod = paragraph.lastIndexOf('。', end);
                int lastQuestion = paragraph.lastIndexOf('？', end);
                int lastExclamation = paragraph.lastIndexOf('！', end);
                
                int cutPoint = Math.max(lastPeriod, Math.max(lastQuestion, lastExclamation));
                if (cutPoint > start) {
                    end = cutPoint + 1;
                }
            }
            
            result.add(paragraph.substring(start, end).trim());
            start = end;
        }
        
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
        return "PARAGRAPH";
    }
}
