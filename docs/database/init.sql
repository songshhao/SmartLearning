-- SmartLC 初始化建库与核心表（MySQL 8.x）
CREATE DATABASE IF NOT EXISTS `SmartLC` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE `SmartLC`;

-- 角色表（RBAC）
CREATE TABLE IF NOT EXISTS `role` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `code` VARCHAR(32) NOT NULL UNIQUE,
  `name` VARCHAR(64) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 用户-角色关联（多对多）
CREATE TABLE IF NOT EXISTS `user_role` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `user_id` BIGINT NOT NULL,
  `role_id` BIGINT NOT NULL,
  UNIQUE KEY `uk_user_role` (`user_id`,`role_id`),
  INDEX `idx_role` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 用户
CREATE TABLE IF NOT EXISTS `user` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `username` VARCHAR(64) NOT NULL UNIQUE,
  `password` VARCHAR(255) NOT NULL,
  `email` VARCHAR(128),
  `phone` VARCHAR(32),
  `username_last_modified_at` DATETIME NULL,
  `nickname_last_modified_at` DATETIME NULL,
  `nickname` VARCHAR(64) NOT NULL,
  `avatar` TEXT,
  `bio` VARCHAR(255),
  `background_image` TEXT,
  `gender` VARCHAR(10), -- male/female/unknown
  `birthday` DATE,
  `country` VARCHAR(64),
  `province` VARCHAR(64),
  `city` VARCHAR(64),
  `district` VARCHAR(64),
  `occupation` VARCHAR(128),
  `school` VARCHAR(128),
  `follow_count` INT DEFAULT 0,
  `follower_count` INT DEFAULT 0,
  `liked_collect_count` INT DEFAULT 0,
  `status` TINYINT DEFAULT 1,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT DEFAULT 0,
  UNIQUE KEY `uk_user_email` (`email`),
  UNIQUE KEY `uk_user_phone` (`phone`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 初始化基础角色
INSERT INTO `role`(`code`,`name`) VALUES
  ('USER','普通用户')
ON DUPLICATE KEY UPDATE `name`=VALUES(`name`);
INSERT INTO `role`(`code`,`name`) VALUES
  ('ADMIN','管理员')
ON DUPLICATE KEY UPDATE `name`=VALUES(`name`);

-- 初始化管理员账号（密码：admin123，对应 BCrypt 哈希）
-- 提示：生产环境请修改密码并使用更强哈希参数
INSERT INTO `user`(`username`,`password`,`nickname`,`status`)
SELECT 'admin', '$2a$10$7Qm3bi7S3Yg8nV7gAqk8xOqXf4f0c9YJmQ9n4i1s4JcP2q0n7G3y6', '管理员', 1
WHERE NOT EXISTS (SELECT 1 FROM `user` WHERE `username`='admin');

-- 赋予管理员角色
INSERT INTO `user_role`(`user_id`,`role_id`)
SELECT u.id, r.id FROM `user` u, `role` r
WHERE u.username='admin' AND r.code='ADMIN'
ON DUPLICATE KEY UPDATE `user_id`=`user_id`;

-- 关注关系
CREATE TABLE IF NOT EXISTS `user_follow` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `user_id` BIGINT NOT NULL,
  `follow_user_id` BIGINT NOT NULL,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY `uk_user_follow` (`user_id`,`follow_user_id`),
  INDEX `idx_follow_user` (`follow_user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 拉黑
CREATE TABLE IF NOT EXISTS `user_block` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `user_id` BIGINT NOT NULL,
  `blocked_user_id` BIGINT NOT NULL,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY `uk_user_block` (`user_id`,`blocked_user_id`),
  INDEX `idx_blocked_user` (`blocked_user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 积分
CREATE TABLE IF NOT EXISTS `point` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `user_id` BIGINT NOT NULL,
  `point` INT NOT NULL DEFAULT 0,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY `uk_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 文章
CREATE TABLE IF NOT EXISTS `article` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `user_id` BIGINT NOT NULL,
  `title` VARCHAR(200) NOT NULL,
  `content` MEDIUMTEXT NOT NULL,
  `cover` VARCHAR(255),
  `media_type` VARCHAR(16),
  `images_json` TEXT,
  `video_url` VARCHAR(255),
  `is_draft` TINYINT DEFAULT 0,
  `view_count` INT DEFAULT 0,
  `like_count` INT DEFAULT 0,
  `collect_count` INT DEFAULT 0,
  `share_count` INT DEFAULT 0,
  `summary_ai` VARCHAR(512),
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT DEFAULT 0,
  INDEX `idx_user_time` (`user_id`,`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 标签
CREATE TABLE IF NOT EXISTS `tag` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `name` VARCHAR(64) NOT NULL UNIQUE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 文章-标签
CREATE TABLE IF NOT EXISTS `article_tag` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `article_id` BIGINT NOT NULL,
  `tag_id` BIGINT NOT NULL,
  UNIQUE KEY `uk_article_tag` (`article_id`,`tag_id`),
  INDEX `idx_tag` (`tag_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 评论（支持父子）
CREATE TABLE IF NOT EXISTS `comment` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `article_id` BIGINT NOT NULL,
  `user_id` BIGINT NOT NULL,
  `parent_id` BIGINT,
  `reply_to_user_id` BIGINT,
  `content` VARCHAR(1000) NOT NULL,
  `like_count` INT DEFAULT 0,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  INDEX `idx_article_parent` (`article_id`,`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 评论点赞
CREATE TABLE IF NOT EXISTS `comment_like` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `comment_id` BIGINT NOT NULL,
  `user_id` BIGINT NOT NULL,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY `uk_comment_like` (`comment_id`,`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 点赞/收藏
CREATE TABLE IF NOT EXISTS `article_like` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `article_id` BIGINT NOT NULL,
  `user_id` BIGINT NOT NULL,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY `uk_like` (`article_id`,`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `article_collect` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `article_id` BIGINT NOT NULL,
  `user_id` BIGINT NOT NULL,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY `uk_collect` (`article_id`,`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 文章分享记录（去重计数）
CREATE TABLE IF NOT EXISTS `article_share` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `article_id` BIGINT NOT NULL,
  `user_id` BIGINT NOT NULL,
  `channel` VARCHAR(32),
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY `uk_share` (`article_id`,`user_id`,`channel`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 用户行为事件（曝光/浏览/停留等）
CREATE TABLE IF NOT EXISTS `user_event` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `user_id` BIGINT NOT NULL,
  `article_id` BIGINT NOT NULL,
  `event_type` VARCHAR(32) NOT NULL, -- expose/view/like/collect/comment
  `duration_ms` INT DEFAULT 0,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  INDEX `idx_user_time` (`user_id`,`create_time`),
  INDEX `idx_article_time` (`article_id`,`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 通知
CREATE TABLE IF NOT EXISTS `notification` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `user_id` BIGINT NOT NULL,
  `type` VARCHAR(32) NOT NULL,
  `content` VARCHAR(255) NOT NULL,
  `actor_user_id` BIGINT,
  `article_id` BIGINT,
  `comment_id` BIGINT,
  `is_read` TINYINT DEFAULT 0,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 群聊/消息
CREATE TABLE IF NOT EXISTS `group_chat` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `name` VARCHAR(128) NOT NULL,
  `owner_id` BIGINT NOT NULL,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `group_message` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `group_id` BIGINT NOT NULL,
  `sender_id` BIGINT NOT NULL,
  `content` VARCHAR(2000) NOT NULL,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `private_message` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `sender_id` BIGINT NOT NULL,
  `receiver_id` BIGINT NOT NULL,
  `content` VARCHAR(2000) NOT NULL,
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 群成员
CREATE TABLE IF NOT EXISTS `group_member` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `group_id` BIGINT NOT NULL,
  `user_id` BIGINT NOT NULL,
  `last_read_message_id` BIGINT DEFAULT 0 COMMENT '群成员最近已读到的群消息ID',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY `uk_group_user` (`group_id`,`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 用户关注关系（匹配现有SocialController的字段结构）
CREATE TABLE IF NOT EXISTS `user_follow` (
  `id` BIGINT PRIMARY KEY AUTO_INCREMENT,
  `user_id` BIGINT NOT NULL COMMENT '关注者ID',
  `follow_user_id` BIGINT NOT NULL COMMENT '被关注者ID',
  `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` TINYINT DEFAULT 0 COMMENT '软删除标志',
  UNIQUE KEY `uk_follow_relation` (`user_id`, `follow_user_id`),
  INDEX `idx_follower` (`user_id`),
  INDEX `idx_followee` (`follow_user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

