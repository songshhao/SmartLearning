USE SmartLC;

ALTER TABLE `group_member`
ADD COLUMN `last_read_message_id` BIGINT DEFAULT 0 COMMENT '群成员最近已读到的群消息ID';

UPDATE `group_member` gm
LEFT JOIN (
  SELECT `group_id`, COALESCE(MAX(`id`), 0) AS `last_message_id`
  FROM `group_message`
  GROUP BY `group_id`
) latest ON latest.`group_id` = gm.`group_id`
SET gm.`last_read_message_id` = COALESCE(latest.`last_message_id`, 0)
WHERE gm.`last_read_message_id` IS NULL OR gm.`last_read_message_id` = 0;
