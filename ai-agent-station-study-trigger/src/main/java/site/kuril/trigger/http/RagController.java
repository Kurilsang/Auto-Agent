package site.kuril.trigger.http;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import site.kuril.api.IRagService;
import site.kuril.api.dto.RagUploadRequest;
import site.kuril.api.response.RagUploadResponse;

import javax.annotation.Resource;

/**
 * RAG控制器
 * 提供RAG文档上传、管理等接口
 * 
 * @author Kuril
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/rag")
@CrossOrigin(origins = "*", maxAge = 3600)
public class RagController {

    @Resource
    private IRagService ragService;

    /**
     * 上传RAG文档接口
     * 支持PDF、Word、TXT等多种格式
     * 
     * @param file 上传的文档文件
     * @param ragId 知识库ID（可选）
     * @param ragName 知识库名称（必填）
     * @param knowledgeTag 知识标签（必填，用于检索时过滤）
     * @param chunkSize 切片大小（可选，默认800）
     * @param chunkOverlap 切片重叠（可选，默认0）
     * @param status 状态（可选，0:禁用 1:启用，默认1）
     * @param description 描述信息（可选）
     * @return 上传结果
     */
    @PostMapping("/upload")
    public RagUploadResponse uploadDocument(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "ragId", required = false) String ragId,
            @RequestParam("ragName") String ragName,
            @RequestParam("knowledgeTag") String knowledgeTag,
            @RequestParam(value = "chunkSize", required = false, defaultValue = "800") Integer chunkSize,
            @RequestParam(value = "chunkOverlap", required = false, defaultValue = "0") Integer chunkOverlap,
            @RequestParam(value = "status", required = false, defaultValue = "1") Integer status,
            @RequestParam(value = "description", required = false) String description) {

        log.info("收到RAG文档上传请求: ragName={}, knowledgeTag={}, fileName={}", 
                ragName, knowledgeTag, file.getOriginalFilename());

        RagUploadRequest request = RagUploadRequest.builder()
                .ragId(ragId)
                .ragName(ragName)
                .knowledgeTag(knowledgeTag)
                .chunkSize(chunkSize)
                .chunkOverlap(chunkOverlap)
                .status(status)
                .description(description)
                .build();

        return ragService.uploadDocument(file, request);
    }

    /**
     * 删除RAG知识库
     * 
     * @param ragId 知识库ID
     * @return 删除结果
     */
    @DeleteMapping("/{ragId}")
    public RagUploadResponse deleteRag(@PathVariable("ragId") String ragId) {
        log.info("收到删除知识库请求: ragId={}", ragId);

        Boolean success = ragService.deleteRag(ragId);
        if (success) {
            return RagUploadResponse.builder()
                    .success(true)
                    .code("0000")
                    .message("知识库删除成功")
                    .ragId(ragId)
                    .build();
        } else {
            return RagUploadResponse.failure("2001", "知识库删除失败");
        }
    }

    /**
     * 查询RAG知识库信息
     * 
     * @param ragId 知识库ID
     * @return 知识库信息
     */
    @GetMapping("/{ragId}")
    public RagUploadResponse getRagInfo(@PathVariable("ragId") String ragId) {
        log.info("收到查询知识库请求: ragId={}", ragId);
        return ragService.getRagInfo(ragId);
    }

    /**
     * 健康检查接口
     * 
     * @return 健康状态
     */
    @GetMapping("/health")
    public RagUploadResponse health() {
        return RagUploadResponse.builder()
                .success(true)
                .code("0000")
                .message("RAG服务运行正常")
                .build();
    }
}
