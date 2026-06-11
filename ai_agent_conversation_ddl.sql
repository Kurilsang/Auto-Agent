-- ================================================================
-- 对话记录持久化 DDL
-- 在 ai_agent_station 数据库中执行
-- ================================================================

-- 对话主表
DROP TABLE IF EXISTS `ai_conversation`;
CREATE TABLE `ai_conversation` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `user_id` bigint DEFAULT NULL COMMENT '用户ID',
    `conversation_id` varchar(64) NOT NULL COMMENT '对话ID（sessionId）',
    `title` varchar(255) DEFAULT NULL COMMENT '对话标题',
    `message_count` int DEFAULT '0' COMMENT '消息数量',
    `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_conversation_id` (`conversation_id`),
    KEY `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='对话记录表';

-- 对话消息表
DROP TABLE IF EXISTS `ai_conversation_message`;
CREATE TABLE `ai_conversation_message` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `conversation_id` varchar(64) NOT NULL COMMENT '对话ID',
    `role` varchar(16) NOT NULL COMMENT '角色（user/ai）',
    `message_type` varchar(32) DEFAULT NULL COMMENT '消息类型',
    `sub_type` varchar(32) DEFAULT NULL COMMENT '子类型',
    `content` text COMMENT '消息内容',
    `step` int DEFAULT NULL COMMENT '步骤序号',
    `sequence` int DEFAULT '0' COMMENT '消息顺序号',
    `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    KEY `idx_conversation_id` (`conversation_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='对话消息表';
