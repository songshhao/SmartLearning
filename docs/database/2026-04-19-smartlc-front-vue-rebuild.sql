-- SmartLearning front-vue 全量重构（阶段一 + 阶段二）增量 SQL
-- 执行前请先在 Navicat 中备份 smartlc 库

ALTER TABLE article
  ADD COLUMN content_type VARCHAR(24) NOT NULL DEFAULT 'article' AFTER video_url,
  ADD COLUMN publish_status VARCHAR(24) NOT NULL DEFAULT 'published' AFTER content_type,
  ADD COLUMN visibility VARCHAR(24) NOT NULL DEFAULT 'public' AFTER publish_status,
  ADD COLUMN media_url VARCHAR(255) NULL AFTER visibility,
  ADD COLUMN cover_url VARCHAR(255) NULL AFTER media_url,
  ADD COLUMN excerpt VARCHAR(512) NULL AFTER cover_url;

CREATE TABLE IF NOT EXISTS emotion_record (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  source_type VARCHAR(32) NOT NULL DEFAULT 'article',
  source_ref_id BIGINT NULL,
  title VARCHAR(160) NOT NULL,
  excerpt VARCHAR(255) NULL,
  emotion_label VARCHAR(32) NOT NULL,
  positive_score INT NOT NULL DEFAULT 0,
  negative_score INT NOT NULL DEFAULT 0,
  confidence_score INT NOT NULL DEFAULT 0,
  emotion_tags_json LONGTEXT NULL,
  suggestion_json LONGTEXT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_emotion_record_user_time (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS study_group_profile (
  id BIGINT NOT NULL AUTO_INCREMENT,
  group_id BIGINT NOT NULL,
  summary VARCHAR(255) NULL,
  notice VARCHAR(512) NULL,
  cover_url VARCHAR(255) NULL,
  category VARCHAR(64) NULL,
  tags_json LONGTEXT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'open',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_study_group_profile_group (group_id),
  KEY idx_study_group_profile_status (status, update_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS system_config (
  id BIGINT NOT NULL AUTO_INCREMENT,
  config_group VARCHAR(64) NOT NULL,
  config_key VARCHAR(128) NOT NULL,
  config_name VARCHAR(128) NOT NULL,
  config_value LONGTEXT NULL,
  value_type VARCHAR(24) NOT NULL DEFAULT 'string',
  description VARCHAR(255) NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'enabled',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_system_config_group_key (config_group, config_key),
  KEY idx_system_config_group_status (config_group, status, update_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO system_config
  (config_group, config_key, config_name, config_value, value_type, description, status)
VALUES
  ('ai_model', 'smartlearning-writer-v1', '智学写作增强模型',
   '{"providerName":"OpenAI Compatible","modelName":"智学写作增强模型","modelCode":"smartlearning-writer-v1","sceneLabel":"AI 写作 / 标题润色","endpoint":"https://api.smartlearning.local/v1/chat/completions","temperature":0.7,"maxTokens":4096,"enabled":true,"defaultModel":true,"description":"负责文章创作、标题建议和内容改写，优先保证结构清晰与表达稳定。"}',
   'json', 'AI 写作 / 标题润色', 'enabled'),
  ('ai_model', 'smartlearning-emotion-v1', '智学情绪分析模型',
   '{"providerName":"OpenAI Compatible","modelName":"智学情绪分析模型","modelCode":"smartlearning-emotion-v1","sceneLabel":"情绪分析 / 建议生成","endpoint":"https://api.smartlearning.local/v1/emotion/analyze","temperature":0.35,"maxTokens":2048,"enabled":true,"defaultModel":false,"description":"负责情绪标签识别、建议总结和趋势报告，偏向稳定和低随机性输出。"}',
   'json', '情绪分析 / 建议生成', 'enabled'),
  ('ai_model', 'smartlearning-video-v1', '视频发布助手模型',
   '{"providerName":"Local Runner","modelName":"视频发布助手模型","modelCode":"smartlearning-video-v1","sceneLabel":"视频标题 / 发布文案","endpoint":"http://127.0.0.1:8089/api/video/publish","temperature":0.55,"maxTokens":3072,"enabled":false,"defaultModel":false,"description":"负责视频标题、封面文案和发布摘要，当前处于灰度关闭状态。"}',
   'json', '视频标题 / 发布文案', 'disabled'),
  ('system_settings', 'siteName', '站点名称', '智学 AI 社区', 'string', '管理端站点名称', 'enabled'),
  ('system_settings', 'siteSlogan', '站点副标题', '让学习、创作与协作在同一条工作流里完成闭环。', 'string', '管理端站点副标题', 'enabled'),
  ('system_settings', 'registrationMode', '注册模式', 'open', 'string', '站点注册开关', 'enabled'),
  ('system_settings', 'aiDefaultProvider', '默认 AI 服务商', 'OpenAI Compatible', 'string', '默认 AI 服务商', 'enabled'),
  ('system_settings', 'autoReviewThreshold', '自动审核阈值', '78', 'number', '自动审核阈值', 'enabled'),
  ('system_settings', 'uploadLimitMb', '上传大小上限', '256', 'number', '上传文件大小上限', 'enabled'),
  ('system_settings', 'allowComment', '允许评论', 'true', 'boolean', '评论功能开关', 'enabled'),
  ('system_settings', 'emailNotify', '邮件通知', 'true', 'boolean', '邮件通知开关', 'enabled'),
  ('system_settings', 'messageNotify', '站内消息通知', 'true', 'boolean', '站内消息通知开关', 'enabled'),
  ('system_settings', 'maintenanceMode', '维护模式', 'false', 'boolean', '系统维护模式', 'enabled'),
  ('system_settings', 'auditKeywords', '审核关键词', '["广告导流","辱骂攻击","违规课程售卖"]', 'json', '审核关键词列表', 'enabled')
ON DUPLICATE KEY UPDATE
  config_name = VALUES(config_name),
  config_value = VALUES(config_value),
  value_type = VALUES(value_type),
  description = VALUES(description),
  status = VALUES(status),
  update_time = CURRENT_TIMESTAMP;

