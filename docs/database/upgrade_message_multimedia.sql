-- 升级消息表以支持多媒体消息（图片、表情、语音等）
-- 执行时间：2025-12-15

-- 1. 为 private_message 表添加消息类型和附件字段
ALTER TABLE `private_message` 
ADD COLUMN `message_type` VARCHAR(20) DEFAULT 'text' COMMENT '消息类型：text文本/image图片/emoji表情/voice语音/article文章分享' AFTER `content`,
ADD COLUMN `attachment_url` VARCHAR(500) NULL COMMENT '附件URL（图片、语音文件等）' AFTER `message_type`,
ADD COLUMN `attachment_data` TEXT NULL COMMENT '附件额外数据（JSON格式，如图片尺寸、语音时长等）' AFTER `attachment_url`;

-- 2. 为 group_message 表添加相同字段（群聊消息）
ALTER TABLE `group_message` 
ADD COLUMN `message_type` VARCHAR(20) DEFAULT 'text' COMMENT '消息类型：text文本/image图片/emoji表情/voice语音/article文章分享' AFTER `content`,
ADD COLUMN `attachment_url` VARCHAR(500) NULL COMMENT '附件URL（图片、语音文件等）' AFTER `message_type`,
ADD COLUMN `attachment_data` TEXT NULL COMMENT '附件额外数据（JSON格式）' AFTER `attachment_url`;

-- 3. 添加索引优化查询
ALTER TABLE `private_message` ADD INDEX `idx_message_type` (`message_type`);
ALTER TABLE `group_message` ADD INDEX `idx_message_type` (`message_type`);

-- 消息类型说明：
-- text: 纯文本消息
-- image: 图片消息（attachment_url存储图片URL）
-- emoji: 表情消息（content存储表情符号或表情包名称）
-- voice: 语音消息（attachment_url存储音频文件URL，attachment_data存储时长等信息）
-- article: 文章分享（content存储文章ID，attachment_data存储文章标题、摘要等）
