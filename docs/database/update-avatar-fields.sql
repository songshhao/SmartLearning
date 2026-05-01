-- 修改用户表的头像和背景图片字段类型，支持base64图片数据
-- 请在MySQL中执行以下命令：

USE SmartLC;

-- 修改avatar字段为TEXT类型
ALTER TABLE user MODIFY COLUMN avatar TEXT;

-- 修改background_image字段为TEXT类型  
ALTER TABLE user MODIFY COLUMN background_image TEXT;

-- 验证修改结果
DESCRIBE user;
