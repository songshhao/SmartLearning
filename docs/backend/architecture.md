### 后端架构设计

技术栈：Spring Boot 3、MyBatis-Plus、Spring Security + JWT、MySQL、WebSocket（消息）、Redis（可选）。

分层说明：
- controller：入参校验、路由转发、返回统一包装
- service：业务编排与事务管理
- mapper：MyBatis-Plus 持久层，少量 XML（复杂 SQL）
- entity/vo/dto：实体与传输对象分离
- config：框架与中间件配置
- security：鉴权、JWT、过滤器、注解
- common：统一返回、错误码、异常、工具

关键中间件：
- MyBatis-Plus：CRUD、分页、Wrapper 条件构造、逻辑删除
- Security：登录、鉴权、权限控制
- WebSocket：群聊/私聊实时消息
- Redis（可选）：热榜缓存、计数去抖

横切关注：
- 日志追踪：请求 ID、审计字段自动填充
- 全局异常：统一异常转换为标准响应
- 统一返回：`Result<T>` 格式与错误码规范

模块边界：详见 `backend/modules/*`


