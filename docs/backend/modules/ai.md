### AI 模块（摘要/情绪/写作助手/推荐辅助）

职责：
- 文章摘要生成（200 字内）
- 内容情绪分析（积极/焦虑/迷茫/平和）
- 写作助手（标题优化/润色）
- 推荐辅助（相似度）

接口：
- POST /api/ai/summary
- POST /api/ai/sentiment
- POST /api/ai/write-assist

实现：后端 Service 调用外部 LLM API，异步/限流/超时保护。


