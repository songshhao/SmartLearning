-- 社区首页推荐排序演示数据
-- 用途：
-- 1. 给本地数据库补一组更真实的文章、标签、互动和浏览时长数据
-- 2. 用来观察社区首页 /api/article/feed 的推荐排序是否符合预期
-- 建议：
-- 1. 先确认已经执行过 docs/database/init.sql 与 docs/database/2026-04-19-smartlc-front-vue-rebuild.sql
-- 2. 再执行本文件
-- 3. 登录“排序验证体验号”查看社区首页推荐
-- 4. 体验号账号：1941038991，密码：admin123

USE `SmartLC`;

START TRANSACTION;

-- 1) 补充一个专门看排序的登录用户，以及几位作者账号
INSERT INTO `user`
(`username`,`password`,`email`,`nickname`,`avatar`,`bio`,`occupation`,`status`,`create_time`,`update_time`)
SELECT '1941038991',
       '$2a$10$7Qm3bi7S3Yg8nV7gAqk8xOqXf4f0c9YJmQ9n4i1s4JcP2q0n7G3y6',
       'rank.demo.viewer@example.com',
       '排序验证体验号',
       '/uploads/demo/avatar-rank-viewer.png',
       '用于验证社区首页推荐排序的测试账号。',
       'AI 培训教练',
       1,
       NOW() - INTERVAL 15 DAY,
       NOW() - INTERVAL 1 DAY
WHERE NOT EXISTS (
  SELECT 1 FROM `user` WHERE `username` = '1941038991'
);

INSERT INTO `user`
(`username`,`password`,`email`,`nickname`,`avatar`,`bio`,`occupation`,`status`,`create_time`,`update_time`)
SELECT seed.username,
       '$2a$10$7Qm3bi7S3Yg8nV7gAqk8xOqXf4f0c9YJmQ9n4i1s4JcP2q0n7G3y6',
       seed.email,
       seed.nickname,
       seed.avatar,
       seed.bio,
       seed.occupation,
       1,
       seed.create_time,
       seed.update_time
FROM (
  SELECT '1941038992' AS username, 'rank.author.a@example.com' AS email, '林老师AI' AS nickname,
         '/uploads/demo/avatar-author-a.png' AS avatar, '擅长把 AI 学习方法拆成可执行的复习步骤。' AS bio,
         'AI 课程讲师' AS occupation, NOW() - INTERVAL 30 DAY AS create_time, NOW() - INTERVAL 6 HOUR AS update_time
  UNION ALL
  SELECT '1941038993', 'rank.author.b@example.com', '晚自习教研室',
         '/uploads/demo/avatar-author-b.png', '分享学习设计、课堂复盘与班级协作流程。',
         '教研老师', NOW() - INTERVAL 28 DAY, NOW() - INTERVAL 10 HOUR
  UNION ALL
  SELECT '1941038994', 'rank.author.c@example.com', '镜头实战派',
         '/uploads/demo/avatar-author-c.png', '专注教育类视频拍摄与封面点击率优化。',
         '视频导演', NOW() - INTERVAL 24 DAY, NOW() - INTERVAL 20 MINUTE
  UNION ALL
  SELECT '1941038995', 'rank.author.d@example.com', '社区工具局',
         '/uploads/demo/avatar-author-d.png', '整理热门工具、协作清单与社区热榜。',
         '社区编辑', NOW() - INTERVAL 20 DAY, NOW() - INTERVAL 4 DAY
) seed
WHERE NOT EXISTS (
  SELECT 1 FROM `user` u WHERE u.`username` = seed.username
);

-- 2) 标签
INSERT INTO `tag` (`name`)
SELECT 'AI 写作'
WHERE NOT EXISTS (SELECT 1 FROM `tag` WHERE `name` = 'AI 写作');

INSERT INTO `tag` (`name`)
SELECT '学习设计'
WHERE NOT EXISTS (SELECT 1 FROM `tag` WHERE `name` = '学习设计');

INSERT INTO `tag` (`name`)
SELECT '视频创作'
WHERE NOT EXISTS (SELECT 1 FROM `tag` WHERE `name` = '视频创作');

INSERT INTO `tag` (`name`)
SELECT '社区热榜'
WHERE NOT EXISTS (SELECT 1 FROM `tag` WHERE `name` = '社区热榜');

-- 3) 两篇仅用于塑造偏好的历史隐藏样本（不会出现在首页）
INSERT INTO `article`
(`user_id`,`title`,`content`,`cover`,`media_type`,`images_json`,`video_url`,
 `content_type`,`publish_status`,`visibility`,`media_url`,`cover_url`,`excerpt`,
 `is_draft`,`view_count`,`like_count`,`collect_count`,`share_count`,`summary_ai`,
 `create_time`,`update_time`,`is_deleted`)
SELECT u.id,
       '排序偏好样本-AI 作业讲评模板库',
       '这是一篇仅用于推荐偏好塑形的隐藏文章，描述如何把 AI 作业讲评分成提问、纠错、二次练习三步。',
       '/uploads/demo/rank-hidden-ai-cover.png',
       'text',
       JSON_ARRAY('/uploads/demo/rank-hidden-ai-1.png'),
       NULL,
       'ai_article',
       'draft',
       'private',
       NULL,
       '/uploads/demo/rank-hidden-ai-cover.png',
       '隐藏样本：AI 写作 + 学习设计 偏好塑形。',
       2,
       18,
       2,
       1,
       0,
       '隐藏样本：AI 写作 + 学习设计 偏好塑形。',
       NOW() - INTERVAL 15 DAY,
       NOW() - INTERVAL 15 DAY,
       0
FROM `user` u
WHERE u.`username` = '1941038992'
  AND NOT EXISTS (
    SELECT 1 FROM `article` a WHERE a.`title` = '排序偏好样本-AI 作业讲评模板库'
  );

INSERT INTO `article`
(`user_id`,`title`,`content`,`cover`,`media_type`,`images_json`,`video_url`,
 `content_type`,`publish_status`,`visibility`,`media_url`,`cover_url`,`excerpt`,
 `is_draft`,`view_count`,`like_count`,`collect_count`,`share_count`,`summary_ai`,
 `create_time`,`update_time`,`is_deleted`)
SELECT u.id,
       '排序偏好样本-课堂复盘提问串联模板',
       '这是一篇仅用于推荐停留时长偏好塑形的隐藏文章，用来强化学习设计方向的浏览时长信号。',
       '/uploads/demo/rank-hidden-lesson-cover.png',
       'text',
       JSON_ARRAY('/uploads/demo/rank-hidden-lesson-1.png'),
       NULL,
       'ai_article',
       'draft',
       'private',
       NULL,
       '/uploads/demo/rank-hidden-lesson-cover.png',
       '隐藏样本：强化学习设计方向的停留时长偏好。',
       2,
       9,
       1,
       0,
       0,
       '隐藏样本：强化学习设计方向的停留时长偏好。',
       NOW() - INTERVAL 12 DAY,
       NOW() - INTERVAL 12 DAY,
       0
FROM `user` u
WHERE u.`username` = '1941038993'
  AND NOT EXISTS (
    SELECT 1 FROM `article` a WHERE a.`title` = '排序偏好样本-课堂复盘提问串联模板'
  );

-- 4) 首页真正可见的演示文章
INSERT INTO `article`
(`user_id`,`title`,`content`,`cover`,`media_type`,`images_json`,`video_url`,
 `content_type`,`publish_status`,`visibility`,`media_url`,`cover_url`,`excerpt`,
 `is_draft`,`view_count`,`like_count`,`collect_count`,`share_count`,`summary_ai`,
 `create_time`,`update_time`,`is_deleted`)
SELECT u.id,
       '【排序验证A】AI 学习路径拆解：3 天搭起期中复习框架',
       '把目标拆成知识点地图、错题清单、每日复盘三段，用 AI 帮你补齐学习路径与薄弱环节。',
       '/uploads/demo/rank-a-cover.png',
       'images',
       JSON_ARRAY('/uploads/demo/rank-a-1.png','/uploads/demo/rank-a-2.png'),
       NULL,
       'ai_article',
       'published',
       'public',
       NULL,
       '/uploads/demo/rank-a-cover.png',
       'AI 学习路径拆解，适合期中复习冲刺。',
       0,
       298,
       34,
       12,
       5,
       '把复习目标拆成每日动作，让 AI 真正参与学习路径规划。',
       NOW() - INTERVAL 6 HOUR,
       NOW() - INTERVAL 6 HOUR,
       0
FROM `user` u
WHERE u.`username` = '1941038992'
  AND NOT EXISTS (
    SELECT 1 FROM `article` a WHERE a.`title` = '【排序验证A】AI 学习路径拆解：3 天搭起期中复习框架'
  );

INSERT INTO `article`
(`user_id`,`title`,`content`,`cover`,`media_type`,`images_json`,`video_url`,
 `content_type`,`publish_status`,`visibility`,`media_url`,`cover_url`,`excerpt`,
 `is_draft`,`view_count`,`like_count`,`collect_count`,`share_count`,`summary_ai`,
 `create_time`,`update_time`,`is_deleted`)
SELECT u.id,
       '【排序验证B】AI 批改提示词模板：让学生先会改再会背',
       '整理一套课堂作业讲评提示词，让学生先知道哪里错、为什么错，再进入背诵和记忆。',
       '/uploads/demo/rank-b-cover.png',
       'images',
       JSON_ARRAY('/uploads/demo/rank-b-1.png'),
       NULL,
       'ai_article',
       'published',
       'public',
       NULL,
       '/uploads/demo/rank-b-cover.png',
       'AI 批改提示词模板，强调会改比会背更重要。',
       0,
       244,
       26,
       10,
       4,
       '适合教师和助教复用的 AI 批改提示词模板。',
       NOW() - INTERVAL 10 HOUR,
       NOW() - INTERVAL 10 HOUR,
       0
FROM `user` u
WHERE u.`username` = '1941038992'
  AND NOT EXISTS (
    SELECT 1 FROM `article` a WHERE a.`title` = '【排序验证B】AI 批改提示词模板：让学生先会改再会背'
  );

INSERT INTO `article`
(`user_id`,`title`,`content`,`cover`,`media_type`,`images_json`,`video_url`,
 `content_type`,`publish_status`,`visibility`,`media_url`,`cover_url`,`excerpt`,
 `is_draft`,`view_count`,`like_count`,`collect_count`,`share_count`,`summary_ai`,
 `create_time`,`update_time`,`is_deleted`)
SELECT u.id,
       '【排序验证C】晚自习社群打卡 SOP：班级群怎么带',
       '从打卡节奏、提醒话术到复盘表单，拆出一份老师能直接上手的晚自习社群运营 SOP。',
       '/uploads/demo/rank-c-cover.png',
       'images',
       JSON_ARRAY('/uploads/demo/rank-c-1.png'),
       NULL,
       'article',
       'published',
       'public',
       NULL,
       '/uploads/demo/rank-c-cover.png',
       '班级晚自习社群打卡 SOP，强调节奏和复盘。',
       0,
       173,
       12,
       4,
       1,
       '适合班主任或教研组直接复用的班级群运营模板。',
       NOW() - INTERVAL 7 HOUR,
       NOW() - INTERVAL 7 HOUR,
       0
FROM `user` u
WHERE u.`username` = '1941038993'
  AND NOT EXISTS (
    SELECT 1 FROM `article` a WHERE a.`title` = '【排序验证C】晚自习社群打卡 SOP：班级群怎么带'
  );

INSERT INTO `article`
(`user_id`,`title`,`content`,`cover`,`media_type`,`images_json`,`video_url`,
 `content_type`,`publish_status`,`visibility`,`media_url`,`cover_url`,`excerpt`,
 `is_draft`,`view_count`,`like_count`,`collect_count`,`share_count`,`summary_ai`,
 `create_time`,`update_time`,`is_deleted`)
SELECT u.id,
       '【排序验证D】视频封面三段式：教育类短视频点击率优化',
       '把封面信息拆成主题、结果、场景三层，让教育类短视频在推荐流里先把点击率拉起来。',
       '/uploads/demo/rank-d-cover.png',
       'video',
       JSON_ARRAY('/uploads/demo/rank-d-cover.png'),
       '/uploads/demo/rank-d-video.mp4',
       'video',
       'published',
       'public',
       '/uploads/demo/rank-d-video.mp4',
       '/uploads/demo/rank-d-cover.png',
       '教育类短视频封面三段式设计方法。',
       0,
       512,
       70,
       16,
       12,
       '高热度视频创作内容，用来对照兴趣不匹配时会不会被压住。',
       NOW() - INTERVAL 4 HOUR,
       NOW() - INTERVAL 4 HOUR,
       0
FROM `user` u
WHERE u.`username` = '1941038994'
  AND NOT EXISTS (
    SELECT 1 FROM `article` a WHERE a.`title` = '【排序验证D】视频封面三段式：教育类短视频点击率优化'
  );

INSERT INTO `article`
(`user_id`,`title`,`content`,`cover`,`media_type`,`images_json`,`video_url`,
 `content_type`,`publish_status`,`visibility`,`media_url`,`cover_url`,`excerpt`,
 `is_draft`,`view_count`,`like_count`,`collect_count`,`share_count`,`summary_ai`,
 `create_time`,`update_time`,`is_deleted`)
SELECT u.id,
       '【排序验证E】社区热榜周报：本周最火的 7 个学习工具',
       '把全社区这周讨论度最高的学习工具和使用场景整理成一份热榜周报。',
       '/uploads/demo/rank-e-cover.png',
       'images',
       JSON_ARRAY('/uploads/demo/rank-e-1.png'),
       NULL,
       'article',
       'published',
       'public',
       NULL,
       '/uploads/demo/rank-e-cover.png',
       '社区热榜周报，用来对照“老但很热”的内容排序位置。',
       0,
       980,
       140,
       16,
       20,
       '老但热度很高的社区工具盘点。',
       NOW() - INTERVAL 4 DAY,
       NOW() - INTERVAL 4 DAY,
       0
FROM `user` u
WHERE u.`username` = '1941038995'
  AND NOT EXISTS (
    SELECT 1 FROM `article` a WHERE a.`title` = '【排序验证E】社区热榜周报：本周最火的 7 个学习工具'
  );

INSERT INTO `article`
(`user_id`,`title`,`content`,`cover`,`media_type`,`images_json`,`video_url`,
 `content_type`,`publish_status`,`visibility`,`media_url`,`cover_url`,`excerpt`,
 `is_draft`,`view_count`,`like_count`,`collect_count`,`share_count`,`summary_ai`,
 `create_time`,`update_time`,`is_deleted`)
SELECT u.id,
       '【排序验证F】今晚刚发：运镜修正 3 动作，录课不再晃',
       '一条刚发布的录课运镜修正视频，用来验证首页是否会在靠前位置注入最新内容。',
       '/uploads/demo/rank-f-cover.png',
       'video',
       JSON_ARRAY('/uploads/demo/rank-f-cover.png'),
       '/uploads/demo/rank-f-video.mp4',
       'video',
       'published',
       'public',
       '/uploads/demo/rank-f-video.mp4',
       '/uploads/demo/rank-f-cover.png',
       '一条很新但热度不高的视频，用来观察新内容注入。',
       0,
       12,
       1,
       0,
       0,
       '用来验证首页会不会给刚发布的新内容基础曝光。',
       NOW() - INTERVAL 20 MINUTE,
       NOW() - INTERVAL 20 MINUTE,
       0
FROM `user` u
WHERE u.`username` = '1941038994'
  AND NOT EXISTS (
    SELECT 1 FROM `article` a WHERE a.`title` = '【排序验证F】今晚刚发：运镜修正 3 动作，录课不再晃'
  );

INSERT INTO `article`
(`user_id`,`title`,`content`,`cover`,`media_type`,`images_json`,`video_url`,
 `content_type`,`publish_status`,`visibility`,`media_url`,`cover_url`,`excerpt`,
 `is_draft`,`view_count`,`like_count`,`collect_count`,`share_count`,`summary_ai`,
 `create_time`,`update_time`,`is_deleted`)
SELECT u.id,
       '【排序验证G】跨班作业讲评 Checklist：老师如何 10 分钟完成一轮反馈',
       '把跨班作业讲评分成统一清单、共性错误归纳和班级差异补充三步，适合晚自习前快速完成。',
       '/uploads/demo/rank-g-cover.png',
       'images',
       JSON_ARRAY('/uploads/demo/rank-g-1.png'),
       NULL,
       'article',
       'published',
       'public',
       NULL,
       '/uploads/demo/rank-g-cover.png',
       '较新的通用学习设计内容，用来观察正常新鲜度加分位置。',
       0,
       80,
       10,
       2,
       1,
       '较新的通用学习设计内容，用来对照 AI 强偏好文章。',
       NOW() - INTERVAL 2 HOUR,
       NOW() - INTERVAL 2 HOUR,
       0
FROM `user` u
WHERE u.`username` = '1941038993'
  AND NOT EXISTS (
    SELECT 1 FROM `article` a WHERE a.`title` = '【排序验证G】跨班作业讲评 Checklist：老师如何 10 分钟完成一轮反馈'
  );

-- 5) 文章标签关系
INSERT INTO `article_tag` (`article_id`,`tag_id`)
SELECT a.id, t.id
FROM `article` a
JOIN `tag` t ON t.`name` = 'AI 写作'
WHERE a.`title` = '排序偏好样本-AI 作业讲评模板库'
  AND NOT EXISTS (
    SELECT 1 FROM `article_tag` at WHERE at.`article_id` = a.id AND at.`tag_id` = t.id
  );

INSERT INTO `article_tag` (`article_id`,`tag_id`)
SELECT a.id, t.id
FROM `article` a
JOIN `tag` t ON t.`name` = '学习设计'
WHERE a.`title` IN (
  '排序偏好样本-AI 作业讲评模板库',
  '排序偏好样本-课堂复盘提问串联模板',
  '【排序验证A】AI 学习路径拆解：3 天搭起期中复习框架',
  '【排序验证B】AI 批改提示词模板：让学生先会改再会背',
  '【排序验证C】晚自习社群打卡 SOP：班级群怎么带',
  '【排序验证G】跨班作业讲评 Checklist：老师如何 10 分钟完成一轮反馈'
)
  AND NOT EXISTS (
    SELECT 1 FROM `article_tag` at WHERE at.`article_id` = a.id AND at.`tag_id` = t.id
  );

INSERT INTO `article_tag` (`article_id`,`tag_id`)
SELECT a.id, t.id
FROM `article` a
JOIN `tag` t ON t.`name` = 'AI 写作'
WHERE a.`title` IN (
  '【排序验证A】AI 学习路径拆解：3 天搭起期中复习框架',
  '【排序验证B】AI 批改提示词模板：让学生先会改再会背'
)
  AND NOT EXISTS (
    SELECT 1 FROM `article_tag` at WHERE at.`article_id` = a.id AND at.`tag_id` = t.id
  );

INSERT INTO `article_tag` (`article_id`,`tag_id`)
SELECT a.id, t.id
FROM `article` a
JOIN `tag` t ON t.`name` = '视频创作'
WHERE a.`title` IN (
  '【排序验证D】视频封面三段式：教育类短视频点击率优化',
  '【排序验证F】今晚刚发：运镜修正 3 动作，录课不再晃'
)
  AND NOT EXISTS (
    SELECT 1 FROM `article_tag` at WHERE at.`article_id` = a.id AND at.`tag_id` = t.id
  );

INSERT INTO `article_tag` (`article_id`,`tag_id`)
SELECT a.id, t.id
FROM `article` a
JOIN `tag` t ON t.`name` = '社区热榜'
WHERE a.`title` = '【排序验证E】社区热榜周报：本周最火的 7 个学习工具'
  AND NOT EXISTS (
    SELECT 1 FROM `article_tag` at WHERE at.`article_id` = a.id AND at.`tag_id` = t.id
  );

-- 6) 给排序验证体验号补偏好行为：收藏 / 点赞 / 浏览时长
INSERT INTO `article_collect` (`article_id`,`user_id`,`create_time`)
SELECT a.id, u.id, NOW() - INTERVAL 8 DAY
FROM `article` a
JOIN `user` u ON u.`username` = '1941038991'
WHERE a.`title` = '排序偏好样本-AI 作业讲评模板库'
  AND NOT EXISTS (
    SELECT 1 FROM `article_collect` ac WHERE ac.`article_id` = a.id AND ac.`user_id` = u.id
  );

INSERT INTO `article_like` (`article_id`,`user_id`,`create_time`)
SELECT a.id, u.id, NOW() - INTERVAL 8 DAY
FROM `article` a
JOIN `user` u ON u.`username` = '1941038991'
WHERE a.`title` = '排序偏好样本-AI 作业讲评模板库'
  AND NOT EXISTS (
    SELECT 1 FROM `article_like` al WHERE al.`article_id` = a.id AND al.`user_id` = u.id
  );

INSERT INTO `user_event` (`user_id`,`article_id`,`event_type`,`duration_ms`,`create_time`)
SELECT u.id, a.id, 'view', 150000, NOW() - INTERVAL 7 DAY
FROM `user` u
JOIN `article` a ON a.`title` = '排序偏好样本-课堂复盘提问串联模板'
WHERE u.`username` = '1941038991'
  AND NOT EXISTS (
    SELECT 1 FROM `user_event` ue
    WHERE ue.`user_id` = u.id AND ue.`article_id` = a.id AND ue.`event_type` = 'view' AND ue.`duration_ms` = 150000
  );

INSERT INTO `user_event` (`user_id`,`article_id`,`event_type`,`duration_ms`,`create_time`)
SELECT u.id, a.id, 'view', 90000, NOW() - INTERVAL 6 DAY
FROM `user` u
JOIN `article` a ON a.`title` = '排序偏好样本-AI 作业讲评模板库'
WHERE u.`username` = '1941038991'
  AND NOT EXISTS (
    SELECT 1 FROM `user_event` ue
    WHERE ue.`user_id` = u.id AND ue.`article_id` = a.id AND ue.`event_type` = 'view' AND ue.`duration_ms` = 90000
  );

-- 7) 给可见演示文章补评论，拉开热度差异
INSERT INTO `comment` (`article_id`,`user_id`,`content`,`like_count`,`create_time`)
SELECT a.id, u.id, c.content, c.like_count, c.create_time
FROM `article` a
JOIN `user` u ON u.`username` = '1941038991'
JOIN (
  SELECT '【排序验证A】AI 学习路径拆解：3 天搭起期中复习框架' AS title, '这个学习路径拆得很细，适合带复习节奏。' AS content, 2 AS like_count, NOW() - INTERVAL 5 HOUR AS create_time
  UNION ALL
  SELECT '【排序验证A】AI 学习路径拆解：3 天搭起期中复习框架', '如果再加一个错题回看清单就更完整了。', 1, NOW() - INTERVAL 4 HOUR
  UNION ALL
  SELECT '【排序验证A】AI 学习路径拆解：3 天搭起期中复习框架', '这个结构拿去做班会复盘也能直接套。', 0, NOW() - INTERVAL 3 HOUR
  UNION ALL
  SELECT '【排序验证A】AI 学习路径拆解：3 天搭起期中复习框架', 'AI 帮助拆目标的这一步很实用。', 1, NOW() - INTERVAL 2 HOUR
  UNION ALL
  SELECT '【排序验证A】AI 学习路径拆解：3 天搭起期中复习框架', '适合期中前两周用起来。', 0, NOW() - INTERVAL 90 MINUTE
  UNION ALL
  SELECT '【排序验证B】AI 批改提示词模板：让学生先会改再会背', '先会改再会背这个顺序很对。', 1, NOW() - INTERVAL 9 HOUR
  UNION ALL
  SELECT '【排序验证B】AI 批改提示词模板：让学生先会改再会背', '提示词模板能不能再给一个英语作文版？', 0, NOW() - INTERVAL 8 HOUR
  UNION ALL
  SELECT '【排序验证B】AI 批改提示词模板：让学生先会改再会背', '拿去给助教做讲评也很方便。', 1, NOW() - INTERVAL 7 HOUR
  UNION ALL
  SELECT '【排序验证B】AI 批改提示词模板：让学生先会改再会背', '这类内容确实更适合老师看。', 0, NOW() - INTERVAL 6 HOUR
  UNION ALL
  SELECT '【排序验证C】晚自习社群打卡 SOP：班级群怎么带', '班级打卡节奏这一块很接地气。', 1, NOW() - INTERVAL 6 HOUR
  UNION ALL
  SELECT '【排序验证C】晚自习社群打卡 SOP：班级群怎么带', '适合复制到班主任群直接用。', 0, NOW() - INTERVAL 5 HOUR
  UNION ALL
  SELECT '【排序验证C】晚自习社群打卡 SOP：班级群怎么带', '复盘表单这个点不错。', 0, NOW() - INTERVAL 4 HOUR
  UNION ALL
  SELECT '【排序验证D】视频封面三段式：教育类短视频点击率优化', '封面三段式挺清楚。', 2, NOW() - INTERVAL 3 HOUR
  UNION ALL
  SELECT '【排序验证D】视频封面三段式：教育类短视频点击率优化', '这个适合做教师 IP。', 1, NOW() - INTERVAL 150 MINUTE
  UNION ALL
  SELECT '【排序验证D】视频封面三段式：教育类短视频点击率优化', '想看你出一期标题优化。', 0, NOW() - INTERVAL 120 MINUTE
  UNION ALL
  SELECT '【排序验证D】视频封面三段式：教育类短视频点击率优化', '这个封面逻辑短视频很吃。', 0, NOW() - INTERVAL 90 MINUTE
  UNION ALL
  SELECT '【排序验证D】视频封面三段式：教育类短视频点击率优化', '点击率确实看封面。', 0, NOW() - INTERVAL 60 MINUTE
  UNION ALL
  SELECT '【排序验证E】社区热榜周报：本周最火的 7 个学习工具', '热榜整理得挺全。', 1, NOW() - INTERVAL 3 DAY
  UNION ALL
  SELECT '【排序验证E】社区热榜周报：本周最火的 7 个学习工具', '就是有点偏工具罗列。', 0, NOW() - INTERVAL 70 HOUR
  UNION ALL
  SELECT '【排序验证E】社区热榜周报：本周最火的 7 个学习工具', '如果能加使用门槛就更好了。', 0, NOW() - INTERVAL 60 HOUR
  UNION ALL
  SELECT '【排序验证E】社区热榜周报：本周最火的 7 个学习工具', '适合新人了解社区热点。', 0, NOW() - INTERVAL 50 HOUR
  UNION ALL
  SELECT '【排序验证E】社区热榜周报：本周最火的 7 个学习工具', '偏总结向，不如模板类内容刚需。', 0, NOW() - INTERVAL 40 HOUR
  UNION ALL
  SELECT '【排序验证E】社区热榜周报：本周最火的 7 个学习工具', '一周一更会比较有价值。', 0, NOW() - INTERVAL 30 HOUR
  UNION ALL
  SELECT '【排序验证G】跨班作业讲评 Checklist：老师如何 10 分钟完成一轮反馈', '这个 checklist 很实用。', 1, NOW() - INTERVAL 100 MINUTE
) c ON c.title = a.`title`
WHERE NOT EXISTS (
  SELECT 1 FROM `comment` cm
  WHERE cm.`article_id` = a.id
    AND cm.`content` = c.content
);

COMMIT;

-- 预期观察方式：
-- 1. 用账号：1941038991 登录用户端社区首页
-- 2. 首屏前几篇大概率会接近：
--    A(强兴趣匹配 + 高热度)
--    F(最新注入，虽然热度低但会被插到前面)
--    B(强兴趣匹配)
--    C(学习设计匹配)
--    D(很热但偏视频创作，不一定压过前面的 AI / 学习设计内容)
--    G(较新的一般学习设计内容)
--    E(很热但更旧、且与该用户兴趣不如前几篇贴合)
-- 3. 如果未登录查看，则更偏向热度 + 新鲜度，D / E 的位置通常会比登录后更靠前。
