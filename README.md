# SmartLearning

SmartLearning 是一个面向学习交流、内容创作、协作互动与后台治理的一体化智能学习社区平台。项目采用前后端分离架构，提供用户端社区产品与管理端后台系统，覆盖文章发布、视频发布、AI 辅助创作、情绪分析、学习小组、私聊群聊、通知提醒、内容审核、标签维护、系统设置与 AI 模型配置等完整业务链路。

本仓库适合作为课程设计、毕业设计、社区平台类项目展示与二次开发基础工程。

## 目录

- [项目亮点](#项目亮点)
- [核心功能](#核心功能)
- [技术栈](#技术栈)
- [目录结构](#目录结构)
- [运行环境](#运行环境)
- [快速开始](#快速开始)
- [文档入口](#文档入口)
- [系统图示](#系统图示)
- [推荐答辩顺序](#推荐答辩顺序)
- [开发说明](#开发说明)
- [安全说明](#安全说明)

## 项目亮点

- 社区首页推荐支持兴趣标签、互动热度、新鲜度与浏览行为等信号综合排序
- 支持文章、图片、视频等多种内容形态发布与互动
- 内置 AI 辅助能力，可用于摘要生成、标题优化、内容润色、情绪分析与工具箱场景
- 支持学习小组、群聊、私聊、系统通知、互动提醒等实时消息能力
- 管理端覆盖内容审核、用户管理、标签维护、系统设置、AI 模型配置等后台能力
- 前后端代码结构清晰，便于答辩展示、模块扩展与后续维护

## 核心功能

### 用户端

- 社区首页与关注动态流
- 文章创作、文章详情、评论、点赞、收藏、分享
- 视频发布与内容展示
- AI 创作辅助：摘要、标题优化、内容润色等
- AI 工具箱与情绪档案
- 学习小组、群聊、私聊、图片消息、表情消息
- 个人主页、点赞/收藏/发布内容管理、黑名单管理、资料设置

### 管理端

- 内容审核与文章预览
- 用户管理与密码重置
- 标签维护与分页管理
- 系统设置与阈值配置
- AI 模型统一配置与连通性测试
- 系统日志与后台统计分析

## 技术栈

### 后端

- Java 21
- Spring Boot 3.3.4
- Spring Security
- JWT
- MyBatis-Plus
- MySQL 8.x
- WebSocket + STOMP
- Spring Mail
- Springdoc OpenAPI + Knife4j

### 前端

- Vue 3
- Vite
- Vue Router
- Pinia
- Tailwind CSS 4
- Axios
- SockJS + STOMP
- Markdown 渲染与图片预览相关组件

## 系统架构

```mermaid
graph LR
    U["用户端 (Vue 3)"] --> B["后端服务 (Spring Boot)"]
    A["管理端 (Vue 3)"] --> B
    B --> D["MySQL"]
    B --> W["WebSocket / STOMP"]
    B --> M["AI 服务 / 模型配置"]
    B --> F["文件上传目录"]
```

完整图示见下方 [系统图示](#系统图示) 章节。

## 目录结构

```text
SmartLearning
├─ src/                            # Spring Boot 后端源码
│  ├─ main/java/com/smartlearing/smartlearning
│  │  ├─ config/                   # 配置类
│  │  ├─ security/                 # 安全、JWT、过滤器
│  │  ├─ modules/                  # 业务模块
│  │  │  ├─ admin/                 # 管理后台
│  │  │  ├─ ai/                    # AI 能力
│  │  │  ├─ article/               # 文章/视频内容
│  │  │  ├─ comment/               # 评论
│  │  │  ├─ emotion/               # 情绪分析
│  │  │  ├─ messaging/             # 私聊/群聊/消息
│  │  │  ├─ notification/          # 通知提醒
│  │  │  ├─ recommend/             # 推荐相关
│  │  │  ├─ social/                # 关注/点赞/收藏/分享
│  │  │  ├─ studygroup/            # 学习小组
│  │  │  ├─ tag/                   # 标签
│  │  │  └─ user/                  # 用户与个人主页
│  └─ main/resources
│     ├─ application.yml           # 后端配置
│     └─ mapper/                   # MyBatis XML
├─ front-vue/                      # Vue 3 前端工程（用户端 + 管理端）
│  ├─ src/api/
│  ├─ src/components/
│  ├─ src/router/
│  ├─ src/views/user/              # 用户端页面
│  └─ src/views/admin/             # 管理端页面
├─ docs/                           # 项目文档、接口说明、数据库脚本
│  ├─ api/
│  ├─ backend/
│  └─ database/
├─ pom.xml                         # Maven 构建配置
└─ README.md
```

## 运行环境

- JDK 21
- Maven 3.9+
- Node.js 20+
- npm 10+
- MySQL 8.x

## 快速开始

### 1. 克隆项目

```bash
git clone <your-repo-url>
cd SmartLearning
```

### 2. 初始化数据库

先在 MySQL 中执行数据库初始化脚本：

- 主初始化脚本：[docs/database/init.sql](docs/database/init.sql)
- 增量脚本目录：[docs/database](docs/database)

推荐流程：

1. 先执行 `docs/database/init.sql`
2. 如果你的数据库是历史版本，再按需补执行 `docs/database/` 下对应的增量 SQL

默认数据库名为 `SmartLC`。

### 3. 检查后端配置

当前项目默认使用本地开发配置，后端核心数据库参数已直接写在 [application.yml](src/main/resources/application.yml) 中：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/SmartLC?useUnicode=true&characterEncoding=UTF-8&useSSL=false&serverTimezone=Asia/Shanghai
    username: root
    password: root
```

如果你的本地 MySQL 账号或密码不同，只需要修改 [application.yml](src/main/resources/application.yml) 里的对应字段即可。

补充说明：

- 默认数据库名为 `SmartLC`
- 默认账号密码按本地开发口径写为 `root / root`
- 邮件配置、JWT 密钥、AI 模型接口参数也已统一写在 [application.yml](src/main/resources/application.yml) 中
- 如果不需要邮件发送或外部 AI 调用，对应账号、密钥留空也不影响基础模块启动

### 4. 启动后端

在项目根目录执行：

```bash
mvn spring-boot:run
```

或打包后运行：

```bash
mvn -DskipTests package
java -jar target/SmartLearning-0.0.1-SNAPSHOT.jar
```

后端默认地址：

- 服务地址：`http://localhost:8080`
- OpenAPI 文档：`http://localhost:8080/swagger-ui.html`
- OpenAPI JSON：`http://localhost:8080/v3/api-docs`

### 5. 启动前端用户端

```bash
cd front-vue
npm install
npm run dev:user
```

用户端默认地址：

- `http://localhost:5173`

### 6. 启动前端管理端

在 `front-vue` 目录下执行：

```bash
npm run dev:admin
```

管理端默认地址：

- `http://localhost:5174`

## 前端构建命令

在 `front-vue` 目录下：

```bash
npm run build:user
npm run build:admin
```

## 后端构建命令

在项目根目录：

```bash
mvn -DskipTests package
```

## 文档入口

- 开发文档总览：[docs/README.md](docs/README.md)
- API 文档目录：[docs/api](docs/api)
- 数据库脚本目录：[docs/database](docs/database)
- 项目图示目录：[docs/diagrams](docs/diagrams)

## 系统图示

以下图示已统一整理到仓库中，适合直接用于 GitHub 展示、课程答辩与论文说明。当前仓库仅保留 `Mermaid 源文件 + SVG 成品`，兼顾可维护性与展示效果。

图示文件索引：

- [系统总体架构图](docs/diagrams/system-architecture.svg)
- [数据库 ER 图](docs/diagrams/database-er.svg)
- [关键业务流程图](docs/diagrams/business-flow.svg)
- [推荐算法流程图](docs/diagrams/recommendation-flow.svg)
- [消息中心实时通信流程图](docs/diagrams/realtime-messaging-flow.svg)
- [后台审核流程图](docs/diagrams/admin-review-flow.svg)
- [AI 模型统一配置与调用流程图](docs/diagrams/ai-config-call-flow.svg)

<details>
<summary>系统总体架构图</summary>

![系统总体架构图](docs/diagrams/system-architecture.svg)

</details>

<details>
<summary>数据库 ER 图</summary>

![数据库 ER 图](docs/diagrams/database-er.svg)

</details>

<details>
<summary>关键业务流程图</summary>

![关键业务流程图](docs/diagrams/business-flow.svg)

</details>

<details>
<summary>推荐算法流程图</summary>

![推荐算法流程图](docs/diagrams/recommendation-flow.svg)

</details>

<details>
<summary>消息中心实时通信流程图</summary>

![消息中心实时通信流程图](docs/diagrams/realtime-messaging-flow.svg)

</details>

<details>
<summary>后台审核流程图</summary>

![后台审核流程图](docs/diagrams/admin-review-flow.svg)

</details>

<details>
<summary>AI 模型统一配置与调用流程图</summary>

![AI 模型统一配置与调用流程图](docs/diagrams/ai-config-call-flow.svg)

</details>

## 推荐答辩顺序

如果你要拿这个仓库去做课程答辩，推荐按下面顺序讲，会比较顺：

1. 先讲系统总体架构图，说明前后端分离、数据库、WebSocket、AI 模型配置的整体关系。
2. 再讲数据库 ER 图，让老师知道核心数据对象有哪些，以及用户、文章、评论、消息、通知之间怎么关联。
3. 然后讲关键业务流程图，说明从内容发布、审核、公开、互动到消息提醒的主链路。
4. 接着讲推荐算法流程图，重点解释兴趣标签、互动热度、新鲜度和浏览时长如何一起参与排序。
5. 再讲消息中心实时通信流程图，说明 WebSocket、STOMP、落库、推送、未读数更新。
6. 然后讲后台审核流程图，说明自动审核阈值、人工审核、系统通知和后台实时刷新。
7. 最后讲 AI 模型统一配置与调用流程图，说明为什么文章创作、AI 工具箱、情绪档案可以共用同一套模型配置。

## 推荐的 GitHub 提交内容

建议提交：

- 后端源码 `src/`
- 前端源码 `front-vue/src/`
- Maven / npm 配置文件
- `docs/` 文档与数据库脚本
- 根目录 `README.md`

建议不要提交：

- `.git/`
- `target/`
- `front-vue/node_modules/`
- 前端构建产物目录
- `uploads/`
- IDE 配置目录
- 本地日志、缓存、临时文件

## 开发说明

- 用户端与管理端共用同一套后端服务
- 消息中心、通知提醒等能力依赖 WebSocket 实时通信
- 文件上传默认按较大体积限制处理，适合图片与视频场景
- 首页推荐、互动提醒、内容审核、AI 工具等模块已按完整业务流组织，适合做功能答辩与演示

## 安全说明

- 不要把真实数据库密码、JWT 密钥、邮箱授权码、模型密钥直接提交到仓库
- 如果项目用于公开展示或部署，建议在提交前把 `application.yml` 中的敏感配置改成你自己的安全值，或改为不纳入版本控制的本地配置
- 若仓库历史里曾出现真实凭据，建议立即轮换后再公开上传

## 适用场景

- 课程设计
- 毕业设计
- 社区平台原型开发
- 智能内容平台项目展示
- 前后端分离综合实训项目

