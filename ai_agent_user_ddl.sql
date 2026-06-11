-- ================================================================
-- 用户表 DDL（多用户隔离支持）
-- 在 ai_agent_station 数据库中执行
-- ================================================================

DROP TABLE IF EXISTS `ai_user`;
CREATE TABLE `ai_user` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `username` varchar(64) NOT NULL COMMENT '用户名',
    `password_hash` varchar(128) NOT NULL COMMENT '密码哈希(SHA-256)',
    `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户表';

-- 为对话记录表添加 user_id 列（多用户隔离）
ALTER TABLE `ai_conversation` 
ADD COLUMN `user_id` bigint DEFAULT NULL COMMENT '用户ID' AFTER `id`,
ADD KEY `idx_user_id` (`user_id`);
