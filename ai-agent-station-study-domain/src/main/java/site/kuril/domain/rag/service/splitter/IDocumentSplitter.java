package site.kuril.domain.rag.service.splitter;

import org.springframework.ai.document.Document;

import java.util.List;

/**
 * 文档切片器接口
 * 
 * @author Kuril
 */
public interface IDocumentSplitter {

    /**
     * 对文档进行切片
     * 
     * @param documents 原始文档列表
     * @return 切片后的文档列表
     */
    List<Document> split(List<Document> documents);

    /**
     * 获取切片器类型
     */
    String getType();
}
