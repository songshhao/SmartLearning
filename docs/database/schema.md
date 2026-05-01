### 数据库设计与规范（MySQL: SmartLC）

命名与通用字段：
- 表名使用 `snake_case`，如 `user`, `article`, `user_follow`
- 主键 `id`，雪花或自增皆可（与 MP 主键策略一致）
- 审计：`create_time`, `update_time`（TIMESTAMP/DATETIME），`is_deleted`（TINYINT 逻辑删除）

核心表（建议初版）：
- user（用户）
- role（角色：USER/ADMIN）
- user_role（用户-角色关联）
- user_follow（关注）
- article（文章/笔记）
- tag（标签）
- article_tag（文章-标签 关联）
- comment（评论，支持父子）
- article_like / article_collect（点赞/收藏）
- notification（通知）
- group_chat / group_message（群组/群消息）
- private_message（私聊消息）
- point / badge（积分/勋章）

索引建议：
- 高频查询列加 BTREE 索引，如 `article(user_id, create_time)`、`comment(article_id, parent_id)`
- 组合索引按照常用过滤顺序设计

MyBatis-Plus 配置：
- 驼峰 ↔ 下划线开启：`map-underscore-to-camel-case=true`
- 逻辑删除：`is_deleted` + 全局配置/注解
- 分页插件：`MybatisPlusInterceptor`

迁移策略：
- 建议引入 Flyway/Liquibase 管理脚本与版本


