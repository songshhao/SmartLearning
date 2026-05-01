### 用户与鉴权 API

POST /api/auth/login
- body: { account, password }  // account 可为 智学账号/邮箱/手机号
- resp: Result<{ token, user: UserVO }>
POST /api/auth/send-code/email?email=xxx
POST /api/auth/send-code/phone?phone=1XXXXXXXXXX

POST /api/auth/register-by-code
- body(json): { account, code }
- 说明：仅校验验证码是否正确，前端据此再调用“register-with-code”完成创建
- resp: { ok: true/false }

POST /api/auth/register-with-code
- body(json): { account, code, nickname, password }
- 说明：一步注册；内部会先校验验证码，再自动生成10位“智学账号”并创建用户
- resp: { userId }

POST /api/auth/login-by-code
- body(json): { account, code }
- 说明：验证码登录（仅已注册用户），返回 JWT
- resp: { token }

GET /api/auth/whoami
- auth: required
- resp: { userId, roles }

POST /api/user/profile/update-username
- auth: required
- form: username（6-15位英文/数字/下划线；一年仅一次）

示例（cURL）：
```bash
curl -X POST \
  "http://localhost:8080/api/user/profile/update-username" \
  -H "Authorization: Bearer <your_jwt>" \
  -H "Content-Type: application/x-www-form-urlencoded" \
  -d "username=smart_user_01"
```

POST /api/user/profile/update-nickname
- auth: required
- form: nickname（长度<=30；7天仅一次）

示例（cURL）：
```bash
curl -X POST \
  "http://localhost:8080/api/user/profile/update-nickname" \
  -H "Authorization: Bearer <your_jwt>" \
  -H "Content-Type: application/x-www-form-urlencoded" \
  -d "nickname=学习者"
```

POST /api/user/profile/update
- auth: required
- json:
  {
    "avatar": "https://...",
    "backgroundImage": "https://...",
    "bio": "100字以内个人简介",
    "gender": "male|female|unknown",
    "birthday": "2000-01-01",
    "country": "中国",
    "province": "广东省",
    "city": "深圳市",
    "district": "南山区",
    "occupation": "后端工程师",
    "school": "XX大学"
  }
- 说明：仅可编辑资料字段；以下为系统统计只读：`followCount`、`followerCount`、`likedCollectCount`
 - 选项来源：性别/职业/地区需从字典接口选择或联想，不允许随意输入
   - 性别：GET `/api/dict/gender` → ["male","female","unknown"]
   - 职业联想：GET `/api/dict/occupation/suggest?q=soft` → ["Software Engineer", ...]
   - 地区级联：
     - 国家：GET `/api/dict/region/countries`
     - 省/州：GET `/api/dict/region/provinces?country=CN`
     - 城市：GET `/api/dict/region/cities?province=GD`
     - 区县：GET `/api/dict/region/districts?city=SZ`

示例（cURL）：
```bash
curl -X POST \
  "http://localhost:8080/api/user/profile/update" \
  -H "Authorization: Bearer <your_jwt>" \
  -H "Content-Type: application/json" \
  -d '{
    "avatar": "https://cdn.example.com/avatars/u1.png",
    "backgroundImage": "https://cdn.example.com/bg/u1.jpg",
    "bio": "热爱学习与分享，100字以内简介",
    "gender": "male",
    "birthday": "2000-01-01",
    "country": "中国",
    "province": "广东省",
    "city": "深圳市",
    "district": "南山区",
    "occupation": "后端工程师",
    "school": "XX大学"
  }'
```

GET /api/user/profile/basic?ids=1,2,3
- 说明：批量查询用户基础信息（用于通知/列表头像昵称展示），按传入顺序返回
- resp 示例：
```json
[
  { "id": 1, "nickname": "小明", "avatar": "https://cdn.example.com/1.png" },
  { "id": 2, "nickname": "小红", "avatar": "https://cdn.example.com/2.png" }
]
```

POST /api/user/{id}/follow | DELETE /api/user/{id}/follow
- auth: required
- resp: Result<Void>

示例（关注）：
```bash
curl -X POST \
  "http://localhost:8080/api/user/123/follow" \
  -H "Authorization: Bearer <your_jwt>"
```

示例（取消关注）：
```bash
curl -X DELETE \
  "http://localhost:8080/api/user/123/follow" \
  -H "Authorization: Bearer <your_jwt>"
```

POST /api/user/{id}/block | DELETE /api/user/{id}/block
- auth: required
- resp: Result<Void>
- 说明：幂等操作；已拉黑再次调用仍返回成功

示例（拉黑）：
```bash
curl -X POST \
  "http://localhost:8080/api/user/123/block" \
  -H "Authorization: Bearer <your_jwt>"
```

示例（解除拉黑）：
```bash
curl -X DELETE \
  "http://localhost:8080/api/user/123/block" \
  -H "Authorization: Bearer <your_jwt>"
```

实体（片段）：user
- 背景图：`background_image`（varchar 255）
- 简介：`bio`（varchar 255，限制100字）
- 性别：`gender`（male/female/unknown）
- 生日：`birthday`（date）
- 地区：`country/province/city/district`
- 职业/学校：`occupation/school`
- 关注/粉丝：`follow_count`/`follower_count`（自动维护）
- 获赞与收藏和：`liked_collect_count`（文章点赞或收藏+1，取消-1，自动维护；不包含评论点赞）

---

### 计数字段说明（只读）

- `follow_count`：我关注的人数
  - 规则：关注 +1，取消关注 -1；幂等与下限保护（不小于 0）
- `follower_count`：关注我的人数
  - 规则：被关注 +1，被取消关注 -1；幂等与下限保护
- `liked_collect_count`：获得的点赞与收藏总和
  - 规则：当我的文章被点赞或被收藏时 +1；对方取消点赞/收藏时 -1；幂等与下限保护
  - 当前统计来源：文章点赞/收藏；后续可扩展至评论点赞


