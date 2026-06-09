package site.kuril.domain.rag.service.splitter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Token智能切片器
 * 按Token数量智能切割文档，适用于代码、其他类型
 * 
 * @author Kuril
 */
@Slf4j
@Component
public class TokenSplitter implements IDocumentSplitter {

    private final TokenTextSplitter tokenTextSplitter;

    public TokenSplitter() {
        // 默认配置：800 token切片，0 overlap
        this.tokenTextSplitter = new TokenTextSplitter(800, 0, 5, 10000, true);
    }

    public TokenSplitter(int chunkSize, int chunkOverlap) {
        this.tokenTextSplitter = new TokenTextSplitter(chunkSize, chunkOverlap, 5, 10000, true);
    }

    @Override
    public List<Document> split(List<Document> documents) {
        log.info("使用Token智能切片器处理文档，文档数量: {}", documents.size());
        List<Document> result = tokenTextSplitter.apply(documents);
        log.info("Token智能切片完成，切片数量: {}", result.size());
        return result;
    }

    @Override
    public String getType() {
        return "TOKEN";
    }
}
