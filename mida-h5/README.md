# 觅搭 H5 · 前端甲 A2 核心端

Vue3 + Vite + Vant4 的移动端 H5 工程，覆盖 `个人规划-前端甲` 里 A2 的核心链路：

登录注册 → 认证中心 → 需求广场 / 详情 / 报名 → 附近的人 / 滑动 → 会话列表 / 聊天 → 钱包 / 转账 / 会员中心 / 二手交易 → 动态信息流 / 发动态 / 个人主页 → 费用分摊 / 增值服务 → 我的 / 编辑资料。

A1 管理后台没有放在这里：`yudao-ui-admin-vue3` 需要先从上游 `YunaiV/ruoyi-vue-pro`（`master-jdk17`）拉完整工程，再叠审核台与配置页，那是独立一套构建。

## 启动

```bash
npm install
npm run dev
```

默认 `http://localhost:5173`，代理到 `http://127.0.0.1:48080`（后端 `local` profile）。

| 环境变量 | 默认 | 说明 |
| --- | --- | --- |
| `VITE_API_BASE` | `/api/v1` | 乙侧前缀；若网关统一走甲侧，改成 `/app-api/mate`（见下方 B2） |
| `VITE_WS_BASE` | 空 | 空表示同源 `/ws`；真机调试可填 `http://192.168.x.x:48080` |
| `VITE_TENANT_ID` | `1` | 底座多租户头 `tenant-id` |
| `VITE_REQUEST_TIMEOUT` | `15000` | 请求超时毫秒 |
| `VITE_API_MODE` | `mock` | `hybrid` 时认证/需求/匹配走 `/app-api/mate`，交易/IM/会员/二手走 `/api/v1`，缺接口的继续 Mock |
| `VITE_REAL_API_BASE` | `/app-api/mate` | 混合模式下后端真实接口前缀 |

真机 / 局域网：`npm run dev -- --host` 已默认开启，手机访问 `http://电脑IP:5173`，后端需把 48080 暴露到局域网。

## 本地 Mock 模式（后端未起也能演示）

`.env.development` 里 `VITE_MOCK=true` 时，请求层走 `src/mock/adapter.js`，不再发真实 HTTP：

- 登录/注册：手机号 11 位、验证码任意 6 位即可；令牌是假的，但流程与真实一致。
- 认证：提交实名认证直接把等级提到 L2，提交学生认证提到 L3，用于演示 1003 引导。
- 需求：5 条种子（含 1 条自己的），支持筛选、翻页、详情、报名、审核、成团、退出。
- 会话与聊天：2 个种子会话，消息含一张需求卡片；发送、撤回、卡片空态都能验。
- 钱包与转账：余额 1280；金额 ≥200 模拟中风险延迟到账，<200 直接到账；撤销、确认收款都能点。
- 会员中心：3 档套餐（月卡 18 / 季卡 48 / 年卡 168），开通直接扣钱包余额，记录写进本机 Mock；续费从当前到期时间往后顺延。
- 二手交易：7 条种子闲置（教材 / 数码 / 生活 / 运动），支持搜索、分类、价格排序；拍下后扣钱包、商品变已售，卖家发货、买家确认收货。种子里有 1 笔待付款买入、1 笔待发货卖出、1 笔待收货买入，三个角色动作都能直接点。

数据存在 `localStorage`（键 `mida_mock_state_v1`），浏览器控制台执行 `__resetMidaMock()` 可一键恢复种子。

后端联调时把 `VITE_MOCK` 改成 `false`（或删掉这一行），请求立即回到 `VITE_API_BASE` 指向的真实服务。


## 真实后端混合模式（认证 / 需求 / 匹配 / 交易 / IM / 二手）

前后端目前只对齐了一部分接口，所以不要直接把 `VITE_MOCK` 全局关掉。混合模式按接口分流：后端有的走 48080，后端没有的继续走前端 Mock，页面不会大面积 404。

```bash
npm run dev:hybrid
```

默认 `http://localhost:5174`，需要后端 `yudao-server` 已在 `48080` 运行，MySQL 在 `3307`，Redis 在 `6379`。

**已经接真实后端**

- 认证：发验证码、注册、登录、本人资料、实名/学校认证提交
- 需求：广场分页、详情、发布、报名、报名列表、报名审核、手动成团
- 匹配：上报定位、附近的人、滑动喜欢/跳过
- 交易：钱包余额、发起转账、转账列表/详情、确认收款、撤销
- IM：会话列表/详情、消息列表与发送、撤回、卡片、黑名单；混合模式使用原生 STOMP `/ws`（query 带 token）
- 会员：套餐列表、会员下单（只创建订单，等支付回调生效）
- 二手：商品列表/详情、发布/下架、下单锁货、订单列表、卖家线下确认完成
- 举报：`POST /reports` 已映射到 `/app-api/mate/report/create`
- 支付订单查询：`GET /orders/{no}`
- 动态：`/feeds` 信息流（推荐/关注/同校）、`/posts` 发布、详情、评论、点赞、收藏
- 个人主页：`/users/{id}/homepage`、`/users/{id}/follows`、`PUT /homepages/config`
- 费用分摊：`/splits/{id}` 查询、填总额、成员确认/拒绝
- 增值服务：`POST /value-added-orders` 下单、`GET /orders/{no}` 查支付状态

**仍然走前端 Mock**

- 编辑资料（后端没有 `PUT` 资料接口）
- 退出需求、查看他人名片（后端没有对应接口）
- 好友列表 / 好友申请（后端没有 `/matches` 好友接口，仍用前端兜底）
- 搭子单聊：后端没有 `POST /sessions`，点「发消息」用本机 `localStorage` 会话（`utils/localChat.js`），消息页会把搭子会话和真实后端会话合并展示
- 从商品详情发起单聊（后端没有 `POST /sessions`，混合模式会提示从消息页进入）
- 会员当前生效状态、会员开通记录（后端只有套餐与下单，支付回调未接）
- 二手担保支付/发货/收货（真实后端是“下单锁货 → 线下确认完成”，没有担保交易）

**本地验证口径**

- 后端固定验证码是 `123456`，不是任意六位；必须先点「获取验证码」再登录
- 两个演示账号已置 L3：`13800138001`（后端联调，钱包 1280）、`13800138002`（小林同学，钱包 500）
- 后端 `nearby` 用 Redis 的 `GEOSEARCH`，本机原来的 Redis 3.0.502 不支持；已换成 `D:\Redis-8.10.3`，版本 `8.10.3`
- 代码集中在 `src/api/hybrid.js`：`/app-api/mate` 走认证/需求/匹配，`/api/v1` 走交易/IM/会员/二手；两套返回字段、分页、时间戳都在这里适配
- 演示数据：4 件二手（教材/数码/运动/生活）、1 条真实单聊会话（含 2 条消息）、1 笔 1 元转账、1 个待支付会员订单
- 之前 Mock 生成的小号会话（如 `/chat/3003`）在真实后端里不存在，混合模式会提示后自动跳回消息页，不再渲染「权限不足」错误页



## 目录

```
src/
├── api/               request.js 统一请求层 + 各模块接口（auth/demand/match/im/trade/membership/secondhand/risk）
├── components/        CursorList、StateView、ChatBubble、ChatCard、TabBar、PostCard
├── composables/       useCursorList
├── constants/         errorCode（错误码→动作）、enums、membership、secondhand（分类与状态）、social（信息流/分摊/增值）
├── router/            路由与登录/等级守卫
├── stores/            Pinia：用户资料与等级
├── utils/             token、幂等键
├── views/             27 个页面
└── ws/                STOMP over SockJS
tests/                 Vitest：错误码、幂等、游标、Mock、搭子、主页与动态等
```

## 契约相关的五个硬约束

**1. 双前缀（B2）**
甲侧 `/app-api/mate/**`、乙侧 `/api/v1/**`。工程只保留一个 `baseURL`，由 `VITE_API_BASE` 决定，避免请求层里维护两套路径。真出现两套并存时，用 nginx 把 `/api/v1` 改写到底座可匹配的路径，不要在页面里硬编码前缀。

**2. 错误码集中映射（B8）**
`constants/errorCode.js` 是唯一文案来源，页面不自己拼“请求失败”：

| 码 | 动作 |
| --- | --- |
| 1001 | 字段提示 |
| 1002 | 清 token 跳登录（含 refresh 失败） |
| 1003 | 跳认证中心，不弹错 |
| 1004 | 提示无权限 |
| 2001 | 提示“同一请求正在处理中，请稍后重试” |
| 2002 | 提示刷新后重试 |
| 3001 / 3002 / 3003 | 充值 / 额度 / 风控提示 |
| 4001 | 提示修改文案 |
| 5001 | 静默，前端不处理 |

`2001` 按交接清单的修正口径写成“处理中”，不写“已返回首次结果”；真正幂等命中走 `code=0` 返回首次结果，前端不会看到 `2001`。

**3. 幂等键**
请求层按 `method + url + body` 生成并缓存 `Idempotency-Key`（`sessionStorage`），重试沿用旧 key，`code=0` 后删除；`2001` 时保留，下一次重试仍是同一 key。

**4. 游标分页**
列表全部走 `CursorList`（`cursor + size → nextCursor + hasMore`，`van-list` 触底加载），没有页码；业务页只写 `fetcher` 与 item 模板。

**5. Long ID 当 String**
后端已序列化为字符串，前端不做 `Number()` 转换；比较归属（发布者、付款方）统一用 `String(...)`。

## 页面与接口对照

| 页面 | 文件 | 依赖接口 |
| --- | --- | --- |
| 登录/注册 | `views/Login.vue` | `#1 sms-codes`、`#2 registrations`、`#3 sessions` |
| 认证中心 | `views/AuthCenter.vue` | `#5 verifications`、`#6 进度`、`#7 profile` |
| 需求广场 | `views/Plaza.vue` | `#13 GET /demands` |
| 需求详情/报名/审核 | `views/DemandDetail.vue` | `#14`、`#15`、`#16`、`#17`、`#18`、`#19` |
| 发布需求 | `views/DemandPublish.vue` | `#12 POST /demands` |
| 附近的人 | `views/Nearby.vue` | `#20 location`、`#21 nearby` |
| 滑卡 | `views/Swipe.vue` | `#22 swipes`、`#23 matches` |
| 会话列表 | `views/SessionList.vue` | `#25 sessions` |
| 我的搭子（好友列表） | `views/Friends.vue` | `#23 GET /matches` |
| 添加搭子 | `views/FriendAdd.vue` | `#21 nearby/users`、`#22 matches/swipes` |
| 聊天 | `views/ChatRoom.vue` | `#27/#28/#29 messages`、`#30 cards`、`#31 blacklists`、`WS /ws` |
| 钱包 | `views/Wallet.vue` | `#39 wallet` |
| 转账 | `views/TransferCreate.vue` | `#34 transfers`、`#38 cancellation` |
| 转账记录 | `views/TransferList.vue` | `#35 transfers`、`#37 receipt` |
| 会员中心 | `views/MembershipCenter.vue` | 混合模式：`GET /api/v1/member-packages`、`POST /api/v1/member-orders`；Mock 模式仍用 `/membership` |
| 二手市场 | `views/Market.vue` | 混合模式：`GET /api/v1/goods`；Mock 模式用 `/secondhand/items` |
| 闲置详情/购买 | `views/MarketDetail.vue` | 混合模式：`GET /api/v1/goods/{id}`、`POST /api/v1/goods/{id}/orders`；Mock 模式另有支付与建会话 |
| 发布闲置 | `views/MarketPublish.vue` | 混合模式：`POST /api/v1/goods` |
| 我的二手 | `views/MarketOrders.vue` | 混合模式：`GET /api/v1/goods-orders`、`PATCH /api/v1/goods-orders/{id}/confirm`、`PATCH /api/v1/goods/{id}/off`；Mock 模式另有支付/发货/收货 |
| 动态信息流 | `views/Feed.vue` | `GET /api/v1/feeds`（recommend/follow/school）、`POST/DELETE /posts/{id}/likes`、`collects` |
| 动态详情 | `views/PostDetail.vue` | `GET /api/v1/posts/{id}`、`/comments`、点赞/收藏、关注作者 |
| 发动态 | `views/PostPublish.vue` | `POST /api/v1/posts`（需 L2，带 Idempotency-Key） |
| 个人主页/主页配置 | `views/UserHomepage.vue` | `GET /api/v1/users/{id}/homepage`、`POST/DELETE /users/{id}/follows`、`PUT /homepages/config` |
| 费用分摊 | `views/SplitOrder.vue` | `GET /api/v1/splits/{id}`、`POST /splits/{id}/total`、`POST /splits/{id}/confirmations` |
| 增值服务 | `views/ValueAdded.vue` | `POST /api/v1/value-added-orders`、`GET /api/v1/orders/{no}` |
| 我的（个人中心） | `views/Profile.vue` | `#7 profile`、退出登录 |
| 编辑资料 | `views/ProfileEdit.vue` | `#8 PUT /users/profile` |

## 聊天实现要点

- 发消息先本地插入 `status=0`（发送中），接口返回 `messageId/sequence` 后才置为已送达；失败置 2，气泡上出现重试按钮，重试沿用同一 `clientMsgId`。
- STOMP 订阅 `/user/queue/messages` 与 `/user/queue/card-update`；混合模式连接后端原生 `/ws?token=...`（不是 SockJS），连接断开后自动退化为 5 秒轮询，用最后一条 `seq` 作为 `cursor` 增量补齐，按 `messageId` 去重。
- 卡片只传 `cardType + bizNo`，正文由 `GET /cards/{cardType}/{bizNo}` 渲染；查不到或报错统一走「卡片内容已失效」空态，前端不拼卡片内容。
- 撤回只对本人、2 分钟内、已落库消息开放。
- 右上角菜单：查看对方资料（`GET /users/{id}/card`）、群成员（`GET /sessions/{id}` 的 members）、举报会话（`POST /reports`，targetType=3）、拉黑、手动刷新。

## A2 的界面细节

- 广场：常用城市选择器（`constants/cities.js`，支持「全部城市」）、活动类型标签、双列瀑布流（`CursorList` 的 `columns=2`）、自己发布的需求打「我发布」标记。
- 需求详情：发起者卡片（L2 以上查名片）、分享链接、举报需求（targetType=2）、报名审核与手动成团。
- 附近：性别筛选（`nearby/users?gender=`）、1/3/10km 半径、点击头像或卡片看名片、直接喜欢（`POST /matches/swipes`）。
- 滑动：支持左右拖拽卡片触发喜欢/跳过，也可以点按钮；匹配成功可直接进会话。
- 转账：场景选择、快捷金额、提交前二次确认；金额 ≥200 提前提示可能延迟到账。
- 个人中心：昵称、签名、头像地址编辑，未保存返回会拦一次。

## 我的搭子（好友）

- 接口文档没有单独的 `friends` / 好友申请接口，所以好友列表复用 `GET /matches`（双向匹配 = 搭子），添加复用 `POST /matches/swipes`（`action=1` 喜欢）；对方也加你时返回 `matched=true + sessionId`，直接进聊天。
- `views/Friends.vue`：搜索昵称/用户 ID、已互相关注列表、每人一条「发消息」和「转账」、底部添加入口；`views/FriendAdd.vue`：从附近的人里挑人加，已是搭子或已发送会置灰。
- 混合模式没有后端建会话接口，给搭子发消息走本机会话（键 `mida:local-chat:*`）：点「发消息」直接进聊天，发出去的文本/需求分享都会留在消息页；真实后端会话仍走 `/api/v1/sessions`，两类会话在消息页合并展示。
- 需求详情「分享给搭子」会弹出搭子选择面板，选中后直接发送到该搭子的会话；也可以复制链接发给微信/QQ。
- 单向添加（对方还没回应）目前把「已发送」状态存在本机 `localStorage`（`utils/friendRequests.js`），刷新仍显示；等后端补好友申请接口后换成服务端状态即可，`api/friend.js` 只改两个函数。
- 搭子之间可以直接转账：搭子列表每人有「转账」按钮，跳到转账页并带上 `payeeId`；转账页也能点「收款搭子」从搭子列表里选人，聊天页右上角菜单加了「转账给对方」。
- Mock 里林一、周舟已是搭子；在附近给阿甘点「加搭子」会模拟双方匹配并自动建一个会话，用来验证完整链路。

## 会员中心

- 入口有两个：个人中心「会员中心」一行，以及钱包页的「会员中心」按钮；顶部会员卡展示当前套餐、到期时间、剩余天数和累计省下的钱。
- 混合模式套餐以后端 `GET /api/v1/member-packages` 为准：基础会员 9.9 / 1 个月、进阶会员 25.9 / 3 个月、年度会员 88 / 12 个月；拉不到后端时退回前端默认套餐。
- 混合模式点「立即开通」只调 `POST /api/v1/member-orders` 创建订单，返回 `orderNo / payUrl`，不会自动扣钱包；支付回调 `POST /api/v1/payment-callbacks` 接通后才发会员权益，所以页面会提示「待支付回调后生效」。
- 纯 Mock 模式仍是月卡 18 / 季卡 48 / 年卡 168，选套餐 → 勾选协议 → 二次确认 → 从钱包余额扣款，成功后立刻显示会员标识和开通记录。
- 会员权益按产品口径写成四条：广场优先曝光、每日搭子推荐 +10、单日转账额度提升到 20,000 元、专属会员标识。

## 二手交易

- 入口：广场顶部「二手市场」横幅、个人中心「二手交易」一行；市场页右上角「我的二手」进订单/闲置管理。
- 混合模式市场数据来自 `GET /api/v1/goods`：教材/数码/生活/运动/其他分类、详情、发布、下架都是真实接口；「我发布的」拉全量后按当前用户过滤。
- 混合模式购买：`POST /api/v1/goods/{id}/orders` 下单锁货，返回 `orderNo`；后端没有钱包支付、发货、收货接口，所以页面不显示支付按钮，改为「待线下确认交易」，避免出现点了没反应的假按钮。
- 二手订单状态已做映射：后端 0 待确认 → 页面待发货（线下模式）、1 完成 → 页面已完成、2 取消 → 页面已取消；商品状态 0 在售 → 1、1 锁定/2 完成 → 2、3 下架 → 3。
- 纯 Mock 模式仍保留完整担保交易：下单扣钱包、卖家发货、买家确认收货；种子数据可把三种角色动作都点一遍。
- 从商品详情「聊一聊」：后端没有 `POST /sessions`，混合模式会提示「请从消息页进入已有会话」；纯 Mock 模式仍会创建单聊。

## 动态与个人主页

- 动态入口在广场导航右侧「动态」，信息流分推荐 / 关注 / 同校三档，双列卡片，支持点赞、收藏、进详情、进作者主页；底部悬浮按钮直接发动态。
- 发动态正文最多 2000 字，最多 3 个图片地址。后端没有图片上传接口，页面明确写的是「填图片 URL」，不是本地选图。
- 动态详情展示全文、图片预览、点赞/收藏、关注作者、评论列表和评论框；评论或动态审核未过时提示「审核中」。
- 评论支持楼中楼回复：只对一级评论显示「回复」，提交时把一级评论的 `commentId` 作为 `parentId`，回复缩进展示并带 `@父评论作者` 前缀；回复的回复不再显示回复按钮。
- 底部弹层（分享给搭子、举报、报名等）在部分浏览器会卡在 Vue Transition 的 `enter-from` 类，导致面板停在屏幕外；`styles/base.css` 统一兜底打开态的 `transform`，关闭动画不受影响。
- 个人主页展示封面渐变、签名、关注/粉丝/动态/闲置统计，可关注/取关；自己的主页可改签名、封面主题和内容顺序，保存走 `PUT /homepages/config`。`coverKey` 后端只当字符串存，前端用 `theme:sunset` 这类 key，不依赖真实图片。

## 费用分摊

- 费用分摊单是需求成团后由后端自动创建的，用户端只能按 `splitId` 查，后端没有「按需求查分摊单」的列表接口，所以页面做的是查询/详情，不伪造列表。
- 状态：0 待填总额、1 待确认、2 确认中、3 完成、4 取消。发起人填总额后按 `memberCount-1` 人均摊；成员逐个确认/拒绝，全员确认才完成。
- 参与人昵称头像用主页接口补，关联需求可跳需求详情。页面入口在个人中心「费用分摊」。

## 增值服务

- 置顶 6 元 / 曝光 12 元，选目标类型（需求/闲置）和目标 ID，创建订单后展示订单号、金额、状态，可刷新支付状态。
- 后端目前只创建订单，返回 `payUrl`，没有真实收银台、不保存 `targetId`，也没有实际置顶/曝光逻辑。页面显著写明这一点，不做假支付按钮。

## 四种状态

每个列表/详情页都覆盖：加载（`StateView` + `van-loading`）、空（`van-empty` + 按场景文案）、错误（展示错误码表里的原文 + 重试）、无权限（路由守卫拦到认证中心，或按钮置灰并说明所需等级）。

## 测试

```bash
npm test
npm run build
```

当前 65 条：`tests/errorCode.spec.js`（错误码映射与 B8 文案）、`tests/idempotency.spec.js`（重试沿用同一 key）、`tests/useCursorList.spec.js`（翻页累加/刷新重置/错误空态）、`tests/mock.spec.js`（Mock 主流程）、`tests/profile.spec.js`（资料规则与昵称校验）、`tests/features.spec.js`（城市数据、性别筛选、群成员、举报、名片字段）、`tests/friends.spec.js`（搭子归一化、搜索、本地申请、匹配建会话、搭子转账）、`tests/localChat.spec.js`（搭子本地会话、序号递增、列表排序）、`tests/hybrid.spec.js`（举报、订单、动态、拼单、二手确认的后端路径映射）、`tests/membership.spec.js`（会员初始态、开通扣款、续费顺延、余额不足）、`tests/secondhand.spec.js`（商品筛选、详情、下单支付、发货收货、发布与建会话）、`tests/social.spec.js`（信息流类型、时间格式化、审核/分摊状态、主页模块顺序、封面兜底、新页面后端路径）。

## 待补

- 图片消息上传：需要底座文件上传接口，目前聊天只支持文本与卡片。
- 二手接口：商品/订单已接 `/api/v1`，但后端没有担保支付的支付、发货、收货接口，目前是线下确认模式；图片上传还缺底座文件接口。
- 会员支付：套餐和下单已接 `/api/v1`，但下单只返回 `payUrl`，需要接通 HMAC 支付回调 `POST /api/v1/payment-callbacks` 才会真正发放权益；会员当前状态和订单列表后端还没有查询接口。
- 单聊创建：后端只有 `GET /sessions`，没有 `POST /sessions`；从需求成团/二手商品发起单聊前，需要后端补创建会话接口。
- 好友申请接口：当前用 `/matches` + 本机「已发送」状态兜底，后端补 `POST /friends/requests`、`GET /friends/requests` 后替换 `api/friend.js`。
- 举报理由编码：前端按 1 骚扰 / 2 虚假身份 / 3 诱导交易 / 4 其他 传 `reason`，需与后端枚举对一次。
- 组件级 UI 单测（Vant 挂载）与真机回归，按 `个人规划` §5 的兼容清单补。
