# 觅搭 A1 管理后台

西昌学院「觅搭」运营审核后台，前端甲负责的 A1 交付。独立的 Vue 3 + Element Plus 工程，不走 RuoYi 自带前端，直接对接 `mida` 后端真实接口。

## 技术栈

- Vue 3.5 + Vite 6
- Element Plus 2.9
- Vue Router 4
- Axios
- 端口 `5180`，开发代理 `/admin-api`、`/api` 到 `http://127.0.0.1:48080`

## 启动

先确认后端 `48080` 已启动，然后在当前目录执行：

```bash
npm install
npm run dev
```

打开 `http://127.0.0.1:5180`，使用后台管理员登录：

```text
账号：admin
密码：admin123
租户：1（登录请求里已自动带 tenant-id）
```

生产构建：

```bash
npm run build
npm run preview
```

预览跑在 `http://127.0.0.1:5181`，同样带 `/admin-api`、`/api` 代理。正式部署时由 Nginx 把这两个前缀转发到后端即可。

## 已实现页面

| 路由 | 页面 | 能力 |
| --- | --- | --- |
| `/login` | 登录 | 调 `/admin-api/system/auth/login`，成功后拉管理员昵称，token 存 localStorage |
| `/dashboard` | 工作台 | 待人工认证、待审内容、待审需求、待受理举报、已通过认证五个统计，加最近认证、待受理举报、内容待办 |
| `/auth-review` | 认证审核 | 状态筛选、分页、详情侧栏、通过/驳回；学籍认证可填学校 ID |
| `/content-review` | 内容审核 | 动态/评论合并队列，`cursor + size` 加载更多，卡片直接通过/驳回 |
| `/demand-review` | 需求审核 | A2 发布先进入待审核；筛选、分页、详情侧栏、通过并招募 / 驳回并关闭 |
| `/reports` | 举报工单 | 状态筛选、分页、SLA 截止时间飘红、详情侧栏、查实/驳回 |
| `/users` | 用户处置 | 用户 ID 查风险档案、认证线索、风险事件、拉黑/解封、风险评分试算 |
| `/settings` | 运营配置 | 套餐、限额、匹配权重、内容风控四个 tab；配置写 `infra_config` |

每页都有 loading、空态、错误提示、403 提示；写操作有按钮 loading 和二次确认；Long 型 ID 全程按字符串处理，避免 JS 精度丢失。

## 接口映射

### 认证审核

- `GET /admin-api/mate/auth-record/page`，参数 `pageNo/pageSize/verifyResult`
- `PUT /admin-api/mate/auth-record/review`，body `recordId/action/reason/schoolId`
- 只有 `verifyResult=3`（待人工）能审核；通过会升级用户等级，学籍认证可写 `schoolId`

### 举报工单

- `GET /admin-api/mate/risk/report/page`，参数 `pageNo/pageSize/status`
- `PUT /admin-api/mate/risk/report/review`，body `reportId/action`，`action=1` 查实、`action=2` 驳回
- 举报对象是用户且查实时，后端自动 `addBlacklist(targetId, 3, ...)`

### 内容审核

- `GET /api/v1/admin/audit-queues`，参数 `status/cursor/size`
- `PUT /api/v1/admin/audit-queues/{bizId}?type=post|comment`，body `{ action: 1 | 2 }`
- 需要请求头 `X-Internal-Token: dev-mida-internal-token`

### 需求审核

- `GET /admin-api/mate/demand/page`，参数 `pageNo/pageSize/status`；`status=1` 待审核、`2` 招募中、`6` 已关闭
- `PUT /admin-api/mate/demand/review`，body `demandId/action`，`action=1` 通过并转招募中、`action=2` 驳回并关闭
- A2 发布需求后后端写 `status=1`（审核中）；通过后才写 `status=2`，广场只查 `status=2`

### 用户与风控

- `GET /admin-api/mate/risk/event/list?userId=`
- `POST /admin-api/mate/risk/blacklist/add`，body `userId/type/reason`
- `DELETE /admin-api/mate/risk/blacklist/remove?userId=`
- `POST /admin-api/mate/risk/score`，body `userId/scene/amount`
- 黑名单类型：`1` 限制发言、`2` 限制交易、`3` 账号封禁

### 运营配置

- `GET /admin-api/infra/config/page`，参数 `pageNo/pageSize/key`
- `POST /admin-api/infra/config/create`
- `PUT /admin-api/infra/config/update`
- 套餐键：`mate.member.plan.monthly / quarterly / annual`
- 限额键：`mate.limit.*`
- 权重键：`mate.weight.*`

### 敏感词

- `GET /admin-api/mate/risk/audit/dict-version`
- `POST /admin-api/mate/risk/audit/check`，body `{ text }`
- `POST /admin-api/mate/risk/audit/reload`，body `{ word }`

## 后端缺口与处理

规划里的三个接口后端还没实现：

- `/api/v1/admin/users`
- `/api/v1/admin/users/{id}/status`
- `/api/v1/admin/configs/{key}`

当前处理：

1. 用户页没有平台用户分页接口，先用「用户 ID + 认证记录线索」定位用户，再查风险事件、做黑名单增删。
2. 运营配置页改用 `infra/config` 通用参数接口，真实落库，不再等 `/configs/{key}`。
3. 黑名单没有列表接口，所以页面不展示“当前封禁列表”，只做按用户 ID 的封禁/解封。

## 本地联调说明

- `.env.local` 里的 `X-Internal-Token` 只适合本地开发；生产建议改成网关或后端转发，不要把内部 token 暴露在浏览器。
- 工作台“已通过认证”取的是认证记录中 `verifyResult=1` 的总数，不是用户等级统计。
- 验收种子数据在 MySQL `ruoyi-vue-pro` 库，ID 段 `21270000000000000xx`；如果重置数据，注意别把待审记录改成终态。

## 目录

```text
mida-admin/
├─ src/
│  ├─ api/          # admin、internal 两个 axios 实例
│  ├─ layout/       # 深色侧栏 + 顶栏
│  ├─ router/       # 登录守卫
│  ├─ styles/       # 品牌橙、布局、卡片、侧栏/弹窗
│  ├─ utils/        # token、时间格式化
│  └─ views/        # 七个业务页面 + 登录 + 工作台
├─ .env.local
├─ vite.config.js
└─ package.json
```
