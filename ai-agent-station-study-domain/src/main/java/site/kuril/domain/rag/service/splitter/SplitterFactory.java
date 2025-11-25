package site.kuril.domain.rag.service.splitter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import site.kuril.domain.rag.model.valobj.DocumentTypeEnum;
import site.kuril.domain.rag.model.valobj.SplitterStrategyEnum;

import javax.annotation.Resource;

/**
 * 切片器工厂
 * 根据文档类型或切片策略返回对应的切片器
 * 
 * @author Kuril
 */
@Slf4j
@Component
public class SplitterFactory {

    @Resource
    private ParagraphSplitter paragraphSplitter;

    @Resource
    private SentenceSplitter sentenceSplitter;

    @Resource
    private LineSplitter lineSplitter;

    @Resource
    private TokenSplitter tokenSplitter;

    /**
     * 根据文档类型获取切片器
     */
    public IDocumentSplitter getSplitterByDocumentType(DocumentTypeEnum documentType) {
        SplitterStrategyEnum strategy = SplitterStrategyEnum.getStrategyByDocumentType(documentType);
        return getSplitterByStrategy(strategy);
    }

    /**
     * 根据切片策略获取切片器
     */
    public IDocumentSplitter getSplitterByStrategy(SplitterStrategyEnum strategy) {
        log.info("获取切片器，策略: {} ({})", strategy.getCode(), strategy.getName());
        
        return switch (strategy) {
            case PARAGRAPH -> paragraphSplitter;
            case SENTENCE -> sentenceSplitter;
            case LINE -> lineSplitter;
            case TOKEN -> tokenSplitter;
        };
    }

    /**
     * 创建自定义Token切片器
     */
    public IDocumentSplitter createTokenSplitter(int chunkSize, int chunkOverlap) {
        log.info("创建自定义Token切片器，chunkSize: {}, chunkOverlap: {}", chunkSize, chunkOverlap);
        return new TokenSplitter(chunkSize, chunkOverlap);
    }
}
