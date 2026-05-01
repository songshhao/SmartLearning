-- 为 private_message 表添加已读状态字段
USE SmartLC;

-- 添加 is_read 字段，默认为 0（未读）
ALTER TABLE `private_message` 
ADD COLUMN `is_read` TINYINT DEFAULT 0 COMMENT '是否已读：0-未读，1-已读';
