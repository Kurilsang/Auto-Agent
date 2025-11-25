package site.kuril.test.rag;

import lombok.extern.slf4j.Slf4j;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.ai.document.Document;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;
import site.kuril.domain.rag.model.valobj.DocumentTypeEnum;
import site.kuril.domain.rag.service.analyzer.DocumentTypeAnalyzer;
import site.kuril.domain.rag.service.splitter.*;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * RAG切片策略测试
 * 
 * @author Kuril
 */
@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class RagSplitterStrategyTest {

    @Resource
    private DocumentTypeAnalyzer documentTypeAnalyzer;

    @Resource
    private SplitterFactory splitterFactory;

    @Resource
    private ParagraphSplitter paragraphSplitter;

    @Resource
    private SentenceSplitter sentenceSplitter;

    @Resource
    private LineSplitter lineSplitter;

    @Resource
    private TokenSplitter tokenSplitter;

    /**
     * 测试文档类型识别 - 小说
     */
    @Test
    public void test_analyzeNovel() {
        String content = """
                第一回 宴桃园豪杰三结义 斩黄巾英雄首立功
                
                话说天下大势，分久必合，合久必分。周末七国分争，并入于秦。
                及秦灭之后，楚、汉分争，又并入于汉。汉朝自高祖斩白蛇而起义，一统天下。
                后来光武中兴，传至献帝，遂分为三国。推其致乱之由，殆始于桓、灵二帝。
                桓帝禁锢善类，崇信宦官。及桓帝崩，灵帝即位，大将军窦武、太傅陈蕃，共相辅佐。
                时有宦官曹节等弄权，窦武、陈蕃谋诛之，机事不密，反为所害。
                """;

        DocumentTypeEnum type = documentTypeAnalyzer.analyzeDocumentType(content, "三国演义.txt");
        log.info("识别的文档类型: {} ({})", type.getCode(), type.getName());
        
        assert type == DocumentTypeEnum.NOVEL;
    }

    /**
     * 测试文档类型识别 - 日志
     */
    @Test
    public void test_analyzeLog() {
        String content = """
                2024-11-24 10:00:00 INFO  [main] o.s.boot.SpringApplication - Starting application
                2024-11-24 10:00:01 DEBUG [main] o.s.boot.SpringApplication - Running with Spring Boot v3.4.3
                2024-11-24 10:00:02 INFO  [main] o.s.context.annotation.AnnotationConfigApplicationContext - Refreshing application context
                2024-11-24 10:00:03 INFO  [main] o.s.web.servlet.DispatcherServlet - Initializing Servlet 'dispatcherServlet'
                2024-11-24 10:00:04 INFO  [main] o.s.web.servlet.DispatcherServlet - Completed initialization
                2024-11-24 10:00:05 INFO  [main] o.s.boot.web.embedded.tomcat.TomcatWebServer - Tomcat started on port 8080
                2024-11-24 10:00:06 ERROR [http-nio-8080-exec-1] o.s.web.servlet.mvc.method.annotation.ExceptionHandler - Exception occurred
                java.lang.NullPointerException: Cannot invoke method on null object
                    at com.example.service.UserService.getUser(UserService.java:45)
                    at com.example.controller.UserController.getUserById(UserController.java:23)
                """;

        DocumentTypeEnum type = documentTypeAnalyzer.analyzeDocumentType(content, "application.log");
        log.info("识别的文档类型: {} ({})", type.getCode(), type.getName());
        
        assert type == DocumentTypeEnum.LOG;
    }

    /**
     * 测试文档类型识别 - 技术文档
     */
    @Test
    public void test_analyzeTechnicalDoc() {
        String content = """
                # Spring Boot 快速入门指南
                
                ## 1. 简介
                
                Spring Boot 是一个基于 Spring 框架的开源 Java 框架，用于创建独立的、生产级别的应用程序。
                它简化了Spring应用的初始搭建以及开发过程。
                
                ## 2. 核心特性
                
                - 自动配置：根据项目依赖自动配置Spring应用
                - 起步依赖：简化Maven配置
                - 内嵌服务器：支持Tomcat、Jetty等
                - 生产就绪：提供健康检查、指标等功能
                
                ## 3. 快速开始
                
                ### 3.1 创建项目
                
                使用Spring Initializr创建一个新的Spring Boot项目：
                
                ```bash
                curl https://start.spring.io/starter.zip \\
                  -d dependencies=web,data-jpa \\
                  -d name=demo -o demo.zip
                ```
                """;

        DocumentTypeEnum type = documentTypeAnalyzer.analyzeDocumentType(content, "spring-boot-guide.md");
        log.info("识别的文档类型: {} ({})", type.getCode(), type.getName());
        
        assert type == DocumentTypeEnum.TECHNICAL_DOC || type == DocumentTypeEnum.ARTICLE;
    }

    /**
     * 测试段落切片器
     */
    @Test
    public void test_paragraphSplitter() {
        String content = """
                这是第一段内容。这段内容讨论了Spring Boot的基本概念和应用场景。
                Spring Boot大大简化了Spring应用的开发过程。
                
                这是第二段内容。这段内容介绍了Spring Boot的核心特性。
                包括自动配置、起步依赖、内嵌服务器等重要功能。
                
                这是第三段内容。这段内容展示了如何快速创建一个Spring Boot项目。
                使用Spring Initializr可以快速生成项目骨架。
                """;

        List<Document> documents = new ArrayList<>();
        documents.add(new Document(content));

        List<Document> chunks = paragraphSplitter.split(documents);
        
        log.info("段落切片结果，切片数量: {}", chunks.size());
        chunks.forEach(chunk -> log.info("切片内容: {}", chunk.getText()));
        
        assert chunks.size() >= 3;
    }

    /**
     * 测试句末切片器
     */
    @Test
    public void test_sentenceSplitter() {
        String content = """
                今天天气真好。我去公园散步。看到很多人在锻炼。心情很愉快。决定明天也来。
                公园里有很多树。树上有很多鸟。鸟儿在欢快地歌唱。人们在树下乘凉。场景很和谐。
                我坐在长椅上休息。旁边有个老人在下棋。我观看了一会儿。棋局很精彩。老人棋艺高超。
                """;

        List<Document> documents = new ArrayList<>();
        documents.add(new Document(content));

        List<Document> chunks = sentenceSplitter.split(documents);
        
        log.info("句末切片结果，切片数量: {}", chunks.size());
        chunks.forEach(chunk -> log.info("切片内容: {}", chunk.getText()));
        
        assert chunks.size() >= 2;
    }

    /**
     * 测试行级切片器
     */
    @Test
    public void test_lineSplitter() {
        StringBuilder content = new StringBuilder();
        for (int i = 1; i <= 100; i++) {
            content.append("2024-11-24 10:00:").append(String.format("%02d", i))
                   .append(" INFO  [main] Test log line ").append(i).append("\n");
        }

        List<Document> documents = new ArrayList<>();
        documents.add(new Document(content.toString()));

        List<Document> chunks = lineSplitter.split(documents);
        
        log.info("行级切片结果，切片数量: {}", chunks.size());
        chunks.forEach(chunk -> {
            int lineCount = chunk.getText().split("\n").length;
            log.info("切片包含行数: {}", lineCount);
        });
        
        assert chunks.size() >= 2;  // 100行应该被切分成至少2个切片
    }

    /**
     * 测试Token智能切片器
     */
    @Test
    public void test_tokenSplitter() {
        String content = """
                package site.kuril.test;
                
                import org.springframework.stereotype.Service;
                
                @Service
                public class UserService {
                    
                    private final UserRepository userRepository;
                    
                    public UserService(UserRepository userRepository) {
                        this.userRepository = userRepository;
                    }
                    
                    public User getUserById(Long id) {
                        return userRepository.findById(id)
                                .orElseThrow(() -> new UserNotFoundException(id));
                    }
                    
                    public User createUser(User user) {
                        validateUser(user);
                        return userRepository.save(user);
                    }
                    
                    private void validateUser(User user) {
                        if (user.getName() == null || user.getName().isEmpty()) {
                            throw new IllegalArgumentException("User name cannot be empty");
                        }
                    }
                }
                """;

        List<Document> documents = new ArrayList<>();
        documents.add(new Document(content));

        List<Document> chunks = tokenSplitter.split(documents);
        
        log.info("Token智能切片结果，切片数量: {}", chunks.size());
        chunks.forEach(chunk -> log.info("切片长度: {} 字符", chunk.getText().length()));
        
        assert chunks.size() >= 1;
    }

    /**
     * 测试切片器工厂
     */
    @Test
    public void test_splitterFactory() {
        // 测试根据文档类型获取切片器
        IDocumentSplitter novelSplitter = splitterFactory.getSplitterByDocumentType(DocumentTypeEnum.NOVEL);
        log.info("小说类型使用切片器: {}", novelSplitter.getType());
        assert "SENTENCE".equals(novelSplitter.getType());

        IDocumentSplitter logSplitter = splitterFactory.getSplitterByDocumentType(DocumentTypeEnum.LOG);
        log.info("日志类型使用切片器: {}", logSplitter.getType());
        assert "LINE".equals(logSplitter.getType());

        IDocumentSplitter techDocSplitter = splitterFactory.getSplitterByDocumentType(DocumentTypeEnum.TECHNICAL_DOC);
        log.info("技术文档类型使用切片器: {}", techDocSplitter.getType());
        assert "PARAGRAPH".equals(techDocSplitter.getType());

        IDocumentSplitter codeSplitter = splitterFactory.getSplitterByDocumentType(DocumentTypeEnum.CODE);
        log.info("代码类型使用切片器: {}", codeSplitter.getType());
        assert "TOKEN".equals(codeSplitter.getType());
    }

    /**
     * 测试完整流程：文档类型识别 + 切片
     */
    @Test
    public void test_fullWorkflow() {
        String content = """
                2024-11-24 10:00:00 ERROR [main] Application startup failed
                2024-11-24 10:00:01 ERROR [main] Exception in thread "main" 
                java.lang.RuntimeException: Database connection failed
                    at com.example.DatabaseConfig.init(DatabaseConfig.java:45)
                2024-11-24 10:00:02 INFO  [main] Attempting to reconnect...
                2024-11-24 10:00:03 INFO  [main] Reconnection successful
                2024-11-24 10:00:04 INFO  [main] Application started successfully
                """;

        // 1. 识别文档类型
        DocumentTypeEnum type = documentTypeAnalyzer.analyzeDocumentType(content, "error.log");
        log.info("步骤1 - 文档类型识别: {} ({})", type.getCode(), type.getName());

        // 2. 选择切片器
        IDocumentSplitter splitter = splitterFactory.getSplitterByDocumentType(type);
        log.info("步骤2 - 选择切片器: {}", splitter.getType());

        // 3. 执行切片
        List<Document> documents = new ArrayList<>();
        documents.add(new Document(content));
        List<Document> chunks = splitter.split(documents);
        
        log.info("步骤3 - 切片完成，切片数量: {}", chunks.size());
        chunks.forEach(chunk -> log.info("切片内容: {}", chunk.getText()));

        assert chunks.size() >= 1;
    }
}
