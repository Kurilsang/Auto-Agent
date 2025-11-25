package site.kuril.domain.rag.service.splitter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 句末切片器
 * 按句子边界切割文档，适用于小说、故事等
 * 
 * @author Kuril
 */
@Slf4j
@Component
public class SentenceSplitter implements IDocumentSplitter {

    // 句子结束标记：句号、问号、感叹号（中英文）
    private static final Pattern SENTENCE_PATTERN = Pattern.compile("[。！？.!?]+[\\s\"'）】]*");

    // 每个切片包含的句子数量
    private static final int SENTENCES_PER_CHUNK = 5;

    // 最大切片长度（字符数）
    private static final int MAX_CHUNK_LENGTH = 1500;

    @Override
    public List<Document> split(List<Document> documents) {
        log.info("使用句末切片器处理文档，文档数量: {}", documents.size());
        
        List<Document> result = new ArrayList<>();
        
        for (Document doc : documents) {
            String content = doc.getText();
            
            // 提取所有句子
            List<String> sentences = extractSentences(content);
            
            // 按句子数量分组
            StringBuilder currentChunk = new StringBuilder();
            int sentenceCount = 0;
            
            for (String sentence : sentences) {
                sentence = sentence.trim();
                
                if (sentence.isEmpty()) {
                    continue;
                }
                
                // 添加句子到当前切片
                if (currentChunk.length() > 0) {
                    currentChunk.append(" ");
                }
                currentChunk.append(sentence);
                sentenceCount++;
                
                // 如果达到句子数量或长度限制，创建切片
                if (sentenceCount >= SENTENCES_PER_CHUNK || currentChunk.length() >= MAX_CHUNK_LENGTH) {
                    result.add(createDocument(currentChunk.toString(), doc));
                    currentChunk = new StringBuilder();
                    sentenceCount = 0;
                }
            }
            
            // 处理剩余内容
            if (currentChunk.length() > 0) {
                result.add(createDocument(currentChunk.toString(), doc));
            }
        }
        
        log.info("句末切片完成，切片数量: {}", result.size());
        return result;
    }

    /**
     * 提取所有句子
     */
    private List<String> extractSentences(String content) {
        List<String> sentences = new ArrayList<>();
        Matcher matcher = SENTENCE_PATTERN.matcher(content);
        
        int lastEnd = 0;
        while (matcher.find()) {
            String sentence = content.substring(lastEnd, matcher.end()).trim();
            if (!sentence.isEmpty()) {
                sentences.add(sentence);
            }
            lastEnd = matcher.end();
        }
        
        // 处理最后一部分内容
        if (lastEnd < content.length()) {
            String lastSentence = content.substring(lastEnd).trim();
            if (!lastSentence.isEmpty()) {
                sentences.add(lastSentence);
            }
        }
        
        return sentences;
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
        return "SENTENCE";
    }
}
