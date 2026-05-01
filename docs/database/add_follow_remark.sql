-- 为 user_follow 表添加备注字段
-- 执行时间: 2025-12-22

ALTER TABLE user_follow ADD COLUMN remark VARCHAR(100) DEFAULT NULL COMMENT '备注名称';

-- 添加索引以提高查询效率（可选）
-- CREATE INDEX idx_follow_user_follower ON follow(user_id, follower_id);
