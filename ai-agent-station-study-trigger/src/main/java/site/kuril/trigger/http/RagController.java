package site.kuril.trigger.http;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import site.kuril.api.IRagService;
import site.kuril.api.dto.KnowledgeItemRequest;
import site.kuril.api.dto.RagUploadRequest;
import site.kuril.api.response.KnowledgeItemResponse;
import site.kuril.api.response.RagUploadResponse;

import javax.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;

/**
 * RAG控制器
 * 提供RAG文档上传、管理、知识库Q&A管理等接口（支持用户隔离）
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

    @Resource
    private HttpServletRequest request;

    /**
     * 从JWT解析当前用户ID
     */
    private Long getCurrentUserId() {
        return (Long) request.getAttribute("userId");
    }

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

        log.info("收到RAG文档上传请求: userId={}, ragName={}, knowledgeTag={}, fileName={}", 
                getCurrentUserId(), ragName, knowledgeTag, file.getOriginalFilename());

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
        log.info("收到删除知识库请求: userId={}, ragId={}", getCurrentUserId(), ragId);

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
        log.info("收到查询知识库请求: userId={}, ragId={}", getCurrentUserId(), ragId);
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

    // ==================== 知识库Q&A管理接口 ====================

    /**
     * 新增知识条目
     */
    @PostMapping("/knowledge")
    public KnowledgeItemResponse addKnowledgeItem(@RequestBody KnowledgeItemRequest req) {
        log.info("收到新增知识条目请求: userId={}, ragId={}", getCurrentUserId(), req.getRagId());
        return ragService.addKnowledgeItem(req, getCurrentUserId());
    }

    /**
     * 编辑知识条目
     */
    @PutMapping("/knowledge")
    public KnowledgeItemResponse updateKnowledgeItem(@RequestBody KnowledgeItemRequest req) {
        log.info("收到编辑知识条目请求: userId={}, kbId={}", getCurrentUserId(), req.getKbId());
        return ragService.updateKnowledgeItem(req, getCurrentUserId());
    }

    /**
     * 删除知识条目
     */
    @DeleteMapping("/knowledge/{kbId}")
    public KnowledgeItemResponse deleteKnowledgeItem(@PathVariable("kbId") String kbId) {
        log.info("收到删除知识条目请求: userId={}, kbId={}", getCurrentUserId(), kbId);
        return ragService.deleteKnowledgeItem(kbId, getCurrentUserId());
    }

    /**
     * 查询知识条目列表
     */
    @GetMapping("/knowledge/list")
    public KnowledgeItemResponse listKnowledgeItems(
            @RequestParam(value = "ragId", required = false) String ragId) {
        log.info("收到查询知识条目列表请求: userId={}, ragId={}", getCurrentUserId(), ragId);
        return ragService.listKnowledgeItems(ragId, getCurrentUserId());
    }

    /**
     * 同步知识条目到pgvector
     */
    @PostMapping("/knowledge/sync")
    public KnowledgeItemResponse syncToPgVector(
            @RequestParam(value = "ragId", required = false) String ragId) {
        log.info("收到同步到pgvector请求: userId={}, ragId={}", getCurrentUserId(), ragId);
        return ragService.syncToPgVector(ragId, getCurrentUserId());
    }
}
