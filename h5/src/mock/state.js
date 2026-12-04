const STORAGE_KEY = 'mida_mock_state_v1'

// 老版本 Mock 数据里只有 3 个附近的人，补齐后“添加搭子”页不至于全是“已是搭子”。
const EXTRA_PEERS = [
  { userId: '2004', nickname: '小北', avatarUrl: '', gender: 2, authLevel: 2, creditScore: 650, signature: '周末拍照、逛展，找人一起' },
  { userId: '2005', nickname: '子墨', avatarUrl: '', gender: 1, authLevel: 3, creditScore: 700, signature: '每晚跑步 5 公里，可带新手' }
]

function timeOffset(minutes) {
  const date = new Date(Date.now() + minutes * 60 * 1000)
  const pad = (value) => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

function seed() {
  const me = {
    userId: '2411030055',
    nickname: '陈秀英',
    avatarUrl: '',
    gender: 2,
    authLevel: 1,
    creditScore: 600,
    schoolId: 10623,
    signature: '西昌学院 计科 2024 级',
    benefits: {},
    // 登录密码 / 支付密码在 Mock 里直接存明文：只用于本地演示，不涉及真实账户安全。
    // payFreezeUntil 存毫秒时间戳，与后端 Redis 冻结键语义一致（连续错 5 次冻 1 小时）。
    password: '',
    payPassword: '',
    payPasswordUpdatedAt: null,
    payFailCount: 0,
    payFreezeUntil: 0
  }

  const peers = [
    { userId: '2001', nickname: '林一', avatarUrl: '', gender: 1, authLevel: 3, creditScore: 690, signature: '每周三次羽毛球，找固定搭子' },
    { userId: '2002', nickname: '周舟', avatarUrl: '', gender: 2, authLevel: 2, creditScore: 660, signature: '咖啡 + 自习，安静不聊天' },
    { userId: '2003', nickname: '阿甘', avatarUrl: '', gender: 1, authLevel: 2, creditScore: 620, signature: '骑行、爬山、拍照都行' }
  ]
  peers.push(...EXTRA_PEERS.map((item) => ({ ...item })))

  // 主页要展示「加入时间 / 常出没城市」，种子数据补上，避免页面出现空行
  // timeOffset 的单位是分钟：96 天 = 96 * 1440 分钟，别按秒写
  me.joinedAt = me.joinedAt || timeOffset(-1440 * 96)
  me.cityCode = me.cityCode || '513401'
  me.schoolId = me.schoolId || 10623
  peers.forEach((peer, index) => {
    peer.joinedAt = peer.joinedAt || timeOffset(-1440 * (60 - index * 7))
    peer.cityCode = peer.cityCode || '513401'
    peer.schoolId = peer.schoolId || (index % 2 === 0 ? 10623 : 10626)
  })

  const demands = [
    {
      demandId: '1001',
      publisherId: '2001',
      title: '周六下午川大打球，3 缺 2',
      activityType: '运动',
      description: '场地已订，室内馆，AA 场地费。',
      startTime: timeOffset(2880),
      endTime: timeOffset(3000),
      locationName: '四川大学望江校区体育馆',
      cityCode: '510107',
      needCount: 4,
      joinedCount: 2,
      genderLimit: 0,
      authLimit: 2,
      feeMode: 1,
      status: 2,
      createdAt: timeOffset(-30)
    },
    {
      demandId: '1002',
      publisherId: '2002',
      title: '周三晚自习搭子，图书馆四楼',
      activityType: '学习',
      description: '19:00-22:00，互不打扰，结束一起走。',
      startTime: timeOffset(1440),
      locationName: '西昌学院图书馆四楼',
      cityCode: '513401',
      needCount: 3,
      joinedCount: 2,
      genderLimit: 2,
      authLimit: 2,
      feeMode: 0,
      status: 2,
      createdAt: timeOffset(-120)
    },
    {
      demandId: '1003',
      publisherId: '2411030055',
      title: '周五火锅拼单，微辣锅底',
      activityType: '餐饮',
      description: '人均 60 左右，AA，人齐就订位。',
      startTime: timeOffset(1200),
      locationName: '春熙路小龙坎',
      cityCode: '510104',
      needCount: 4,
      joinedCount: 1,
      genderLimit: 0,
      authLimit: 1,
      feeMode: 1,
      status: 2,
      createdAt: timeOffset(-45)
    },
    {
      demandId: '1004',
      publisherId: '2003',
      title: '周日骑行邛海一圈，新手可跟',
      activityType: '出行',
      description: '早上 8 点集合，均速 18，自备车。',
      startTime: timeOffset(4320),
      locationName: '邛海湿地公园门口',
      cityCode: '513401',
      needCount: 5,
      joinedCount: 2,
      genderLimit: 0,
      authLimit: 1,
      feeMode: 0,
      status: 2,
      createdAt: timeOffset(-200)
    },
    {
      demandId: '1005',
      publisherId: '2001',
      title: '周五晚羽毛球，已成团',
      activityType: '运动',
      startTime: timeOffset(-1440),
      locationName: '凉山州体育馆',
      cityCode: '513401',
      needCount: 4,
      joinedCount: 4,
      genderLimit: 0,
      authLimit: 2,
      feeMode: 1,
      status: 3,
      createdAt: timeOffset(-3000)
    }
  ]

  const sessions = [
    {
      sessionId: '3001',
      type: 1,
      memberCount: 2,
      unreadCount: 2,
      title: '林一',
      name: '',
      peerUserId: '2001',
      peerId: '2001',
      peerNickname: '林一',
      peerAuthLevel: 3,
      target: { userId: '2001', nickname: '林一', avatarUrl: '' },
      lastSenderId: '2001',
      lastSenderNickname: '林一',
      lastContent: '周六那场还缺一个人，你来吗？',
      stranger: false,
      lastMessage: { contentType: 1, content: '周六那场还缺一个人，你来吗？', createdAt: timeOffset(-8) },
      updatedAt: timeOffset(-8)
    },
    {
      sessionId: '3002',
      type: 2,
      memberCount: 3,
      unreadCount: 0,
      title: '周五火锅拼单群',
      name: '周五火锅拼单群',
      members: [
        { userId: '2411030055', nickname: '陈秀英', role: 1 },
        { userId: '2001', nickname: '林一', role: 0 },
        { userId: '2002', nickname: '周舟', role: 0 }
      ],
      lastSenderId: '2002',
      lastSenderNickname: '周舟',
      lastContent: '',
      lastMessage: { contentType: 3, content: '', createdAt: timeOffset(-50) },
      updatedAt: timeOffset(-50)
    }
  ]

  const messages = {
    3001: [
      { messageId: '9001', sessionId: '3001', seq: 1, senderId: '2001', contentType: 1, content: '你好，看到你也想打羽毛球', status: 1, createdAt: timeOffset(-20) },
      { messageId: '9002', sessionId: '3001', seq: 2, senderId: '2411030055', contentType: 1, content: '对，周六下午我有空', status: 1, createdAt: timeOffset(-18) },
      {
        messageId: '9003',
        sessionId: '3001',
        seq: 3,
        senderId: '2001',
        contentType: 3,
        cardType: 1,
        bizNo: '1001',
        status: 1,
        createdAt: timeOffset(-12)
      },
      { messageId: '9004', sessionId: '3001', seq: 4, senderId: '2001', contentType: 1, content: '周六那场还缺一个人，你来吗？', status: 1, createdAt: timeOffset(-8) }
    ],
    3002: [
      { messageId: '9101', sessionId: '3002', seq: 1, senderId: '2411030055', contentType: 1, content: '人齐了我去订位', status: 1, createdAt: timeOffset(-60) },
      { messageId: '9102', sessionId: '3002', seq: 2, senderId: '2002', contentType: 3, cardType: 2, bizNo: 'T20261127001', status: 1, createdAt: timeOffset(-50) }
    ]
  }

  const transfers = [
    {
      transferNo: 'T20261127001',
      payerId: '2002',
      payeeId: '2411030055',
      amount: '60.00',
      scene: 2,
      status: 1,
      riskLevel: 1,
      delayUntil: timeOffset(4),
      remark: '火锅 AA',
      direction: 2,
      createdAt: timeOffset(-30)
    }
  ]

  const secondhandItems = [
    {
      itemId: 'S1001',
      title: '九成新山地自行车，通勤代步',
      price: '320.00',
      originalPrice: '899.00',
      category: '运动',
      condition: '九成新',
      description: '骑了半年，刹车和变速都正常，送车锁和打气筒。西昌学院附近可面交，也可以帮送到湿地公园。',
      imageUrl: '',
      cityCode: '513401',
      sellerId: '2003',
      sellerName: '阿甘',
      sellerAuthLevel: 2,
      status: 1,
      viewCount: 86,
      createdAt: timeOffset(-180)
    },
    {
      itemId: 'S1002',
      title: '大学物理教材 + 习题册',
      price: '25.00',
      originalPrice: '68.00',
      category: '教材',
      condition: '九成新',
      description: '上册和习题册，笔记不多，重点章节有少量标注。适合大二补课或提前预习。',
      imageUrl: '',
      cityCode: '513401',
      sellerId: '2001',
      sellerName: '林一',
      sellerAuthLevel: 3,
      status: 1,
      viewCount: 43,
      createdAt: timeOffset(-320)
    },
    {
      itemId: 'S1003',
      title: '富士拍立得相机，含 10 张相纸',
      price: '260.00',
      originalPrice: '599.00',
      category: '数码',
      condition: '七成新',
      description: '功能正常，外壳有轻微使用痕迹，镜头干净。送收纳袋和 10 张相纸，拍完再决定要不要入坑。',
      imageUrl: '',
      cityCode: '510100',
      sellerId: '2002',
      sellerName: '周舟',
      sellerAuthLevel: 2,
      status: 1,
      viewCount: 121,
      createdAt: timeOffset(-90)
    },
    {
      itemId: 'S1004',
      title: '宿舍护眼台灯，三档调光',
      price: '15.00',
      originalPrice: '49.00',
      category: '生活',
      condition: '九成新',
      description: 'USB 供电，三档色温，晚上自习够用。搬宿舍带不走，西昌学院校内自提。',
      imageUrl: '',
      cityCode: '513401',
      sellerId: '2004',
      sellerName: '小北',
      sellerAuthLevel: 2,
      status: 1,
      viewCount: 29,
      createdAt: timeOffset(-60)
    },
    {
      itemId: 'S1005',
      title: '羽毛球拍一对，适合新手',
      price: '80.00',
      originalPrice: '260.00',
      category: '运动',
      condition: '有使用痕迹',
      description: '两支拍子，磅数适合入门，手柄缠了减震胶。每周三在体育馆打球，可以当面试拍。',
      imageUrl: '',
      cityCode: '513401',
      sellerId: '2005',
      sellerName: '子墨',
      sellerAuthLevel: 3,
      status: 1,
      viewCount: 57,
      createdAt: timeOffset(-240)
    },
    {
      itemId: 'S1006',
      title: '大学英语四级真题册',
      price: '20.00',
      originalPrice: '45.00',
      category: '教材',
      condition: '七成新',
      description: '真题做过两套，答案解析完整。已经出给同校同学，留个记录。',
      imageUrl: '',
      cityCode: '513401',
      sellerId: me.userId,
      sellerName: me.nickname,
      sellerAuthLevel: 3,
      status: 2,
      viewCount: 18,
      createdAt: timeOffset(-1440)
    },
    {
      itemId: 'S1007',
      title: '折叠小书桌，宿舍床上用',
      price: '35.00',
      originalPrice: '89.00',
      category: '生活',
      condition: '九成新',
      description: '桌面没有划痕，承重够用。已经卖给同校同学，留个交易记录。',
      imageUrl: '',
      cityCode: '513401',
      sellerId: '2004',
      sellerName: '小北',
      sellerAuthLevel: 2,
      status: 2,
      viewCount: 32,
      createdAt: timeOffset(-2880)
    }
  ]

  const secondhandOrders = [
    {
      orderNo: 'SH20261128001',
      itemId: 'S1003',
      itemTitle: '富士拍立得相机，含 10 张相纸',
      itemCategory: '数码',
      amount: '260.00',
      buyerId: me.userId,
      buyerName: me.nickname,
      sellerId: '2002',
      sellerName: '周舟',
      status: 1,
      createdAt: timeOffset(-25),
      paidAt: '',
      shippedAt: '',
      completedAt: ''
    },
    {
      orderNo: 'SH20261128002',
      itemId: 'S1006',
      itemTitle: '大学英语四级真题册',
      itemCategory: '教材',
      amount: '20.00',
      buyerId: '2001',
      buyerName: '林一',
      sellerId: me.userId,
      sellerName: me.nickname,
      status: 2,
      createdAt: timeOffset(-120),
      paidAt: timeOffset(-100),
      shippedAt: '',
      completedAt: ''
    },
    {
      orderNo: 'SH20261128003',
      itemId: 'S1007',
      itemTitle: '折叠小书桌，宿舍床上用',
      itemCategory: '生活',
      amount: '35.00',
      buyerId: me.userId,
      buyerName: me.nickname,
      sellerId: '2004',
      sellerName: '小北',
      status: 3,
      createdAt: timeOffset(-320),
      paidAt: timeOffset(-300),
      shippedAt: timeOffset(-200),
      completedAt: ''
    }
  ]

  // 动态：主页「动态」tab 与 /feed 共用一份数据。
  // 没有真实图片资源，images 一律留空，卡片会走纯文字版式，不会出现裂图。
  const posts = [
    {
      postId: 'P1001',
      userId: '2001',
      content: '周六的羽毛球还差 2 个人，室内馆 2 小时，AA 场地费。新手也欢迎，我带头热身。',
      images: [],
      topic: '运动',
      cityCode: '513401',
      likeCount: 12,
      commentCount: 3,
      liked: false,
      collected: false,
      auditStatus: 1,
      createTime: timeOffset(-46)
    },
    {
      postId: 'P1002',
      userId: '2002',
      content: '图书馆四楼的自习位最近很空，19:00 之后基本没人抢。安静搭子可以约起来。',
      images: [],
      topic: '学习',
      cityCode: '513401',
      likeCount: 8,
      commentCount: 1,
      liked: false,
      collected: false,
      auditStatus: 1,
      createTime: timeOffset(-150)
    },
    {
      postId: 'P1003',
      userId: '2003',
      content: '今天骑了 32 公里，从学校到邛海边再回来，风有点大但很爽。周末想一起的举手。',
      images: [],
      topic: '运动',
      cityCode: '513401',
      likeCount: 21,
      commentCount: 5,
      liked: true,
      collected: false,
      auditStatus: 1,
      createTime: timeOffset(-320)
    },
    {
      postId: 'P1004',
      userId: me.userId,
      content: '专业课的笔记整理完了，计科的学弟学妹要的话我发电子版，别客气。',
      images: [],
      topic: '学习',
      cityCode: '513401',
      likeCount: 6,
      commentCount: 2,
      liked: false,
      collected: false,
      auditStatus: 1,
      createTime: timeOffset(-600)
    },
    {
      postId: 'P1005',
      userId: '2004',
      content: '这周拍了三卷胶卷，西昌的光真的绝。有空一起扫街，我带了备用相机。',
      images: [],
      topic: '摄影',
      cityCode: '513401',
      likeCount: 17,
      commentCount: 4,
      liked: false,
      collected: true,
      auditStatus: 1,
      createTime: timeOffset(-1200)
    },
    {
      postId: 'P1006',
      userId: '2005',
      content: '夜跑打卡第 14 天，5 公里配速 6 分 10。想跑步但怕坚持不下来的，可以跟我一起。',
      images: [],
      topic: '运动',
      cityCode: '513401',
      likeCount: 9,
      commentCount: 0,
      liked: false,
      collected: false,
      auditStatus: 1,
      createTime: timeOffset(-1800)
    },
    {
      postId: 'P1007',
      userId: '2001',
      content: '把闲置的球拍挂到二手集市了，88 元，同校可以当面验货。',
      images: [],
      topic: '二手',
      cityCode: '513401',
      likeCount: 4,
      commentCount: 1,
      liked: false,
      collected: false,
      auditStatus: 1,
      createTime: timeOffset(-2600)
    }
  ]

  // 关注关系：userId 关注 targetId。粉丝数/关注数都由它算，避免两处对不上。
  const follows = [
    { userId: me.userId, targetId: '2001', createdAt: timeOffset(-4320) },
    { userId: me.userId, targetId: '2003', createdAt: timeOffset(-2880) },
    { userId: '2001', targetId: me.userId, createdAt: timeOffset(-4000) },
    { userId: '2002', targetId: me.userId, createdAt: timeOffset(-2200) },
    { userId: '2003', targetId: me.userId, createdAt: timeOffset(-1500) },
    { userId: '2004', targetId: me.userId, createdAt: timeOffset(-900) },
    { userId: '2004', targetId: '2001', createdAt: timeOffset(-800) },
    { userId: '2005', targetId: '2003', createdAt: timeOffset(-700) }
  ]

  const postComments = {
    P1001: [
      { commentId: 'C1001', postId: 'P1001', userId: '2003', content: '算我一个，我带球。', createTime: timeOffset(-40) },
      { commentId: 'C1002', postId: 'P1001', userId: me.userId, content: '几点开始？我下午有空。', createTime: timeOffset(-35) }
    ],
    P1003: [
      { commentId: 'C1003', postId: 'P1003', userId: '2005', content: '周末算我，配速别太快。', createTime: timeOffset(-300) }
    ]
  }

  return {
    user: me,
    peers,
    posts,
    follows,
    postComments,
    // 主页配置按 userId 存：签名/封面/模块顺序/兴趣标签
    homepageConfigs: {},
  
    demands,
    signups: {},
    matches: [
      { matchId: '8001', userId: '2001', nickname: '林一', sessionId: '3001', createdAt: timeOffset(-43200) },
      { matchId: '8002', userId: '2002', nickname: '周舟', sessionId: '', createdAt: timeOffset(-1800) }
    ],
    sessions,
    messages,
    wallet: { available: '1280.00', frozen: '0.00', remainQuota: '5000.00' },
    transfers,
    secondhandItems,
    secondhandOrders,
    membership: {
      status: 0,
      planId: '',
      planName: '',
      expireAt: '',
      totalSaved: '0.00'
    },
    membershipOrders: [],
    verification: null,
    verifications: [],
    creditLogs: [
      { id: 'C6', delta: -10, afterScore: 590, bizType: 'PAY_FROZEN', reason: '支付密码连续错误被冻结', createTime: timeOffset(-360) },
      { id: 'C5', delta: 1, afterScore: 600, bizType: 'PAY_ON_TIME', reason: '按时支付订单', createTime: timeOffset(-1440) },
      { id: 'C4', delta: 2, afterScore: 599, bizType: 'TRADE_DONE', reason: '完成一笔二手交易', createTime: timeOffset(-2880) },
      { id: 'C3', delta: 1, afterScore: 597, bizType: 'PAY_ON_TIME', reason: '按时支付订单', createTime: timeOffset(-4320) },
      { id: 'C2', delta: 2, afterScore: 596, bizType: 'TRADE_DONE', reason: '完成一笔二手交易', createTime: timeOffset(-7200) },
      { id: 'C1', delta: 600, afterScore: 600, bizType: 'AUTH', reason: '实名认证通过，建立基础信用', createTime: timeOffset(-43200) }
    ],
    seq: 9102
  }
}

export function loadState() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (raw) return migrate(JSON.parse(raw))
  } catch (e) {
    // ignore broken cache
  }
  const state = seed()
  saveState(state)
  return state
}

function migrate(state) {
  if (!Array.isArray(state.peers)) state.peers = []
  let changed = false
  EXTRA_PEERS.forEach((peer) => {
    if (!state.peers.some((item) => String(item.userId) === peer.userId)) {
      state.peers.push({ ...peer })
      changed = true
    }
  })
  if (!state.membership || typeof state.membership !== 'object') {
    state.membership = { status: 0, planId: '', planName: '', expireAt: '', totalSaved: '0.00' }
    changed = true
  }
  if (!Array.isArray(state.membershipOrders)) {
    state.membershipOrders = []
    changed = true
  }
  if (!Array.isArray(state.secondhandItems) || !Array.isArray(state.secondhandOrders)) {
    const fresh = seed()
    const me = state.user || fresh.user
    state.secondhandItems = fresh.secondhandItems.map((item) => (
      String(item.sellerId) === String(me.userId) ? { ...item, sellerName: me.nickname } : item
    ))
    state.secondhandOrders = fresh.secondhandOrders.map((order) => ({
      ...order,
      buyerName: String(order.buyerId) === String(me.userId) ? me.nickname : order.buyerName,
      sellerName: String(order.sellerId) === String(me.userId) ? me.nickname : order.sellerName
    }))
    changed = true
  }
  if (!state.user || typeof state.user !== 'object') {
    state.user = seed().user
    changed = true
  }
  // 老缓存没有密码字段，补齐成"未设置"，否则设置完密码再读还是 undefined
  if (typeof state.user.password !== 'string') {
    state.user.password = ''
    changed = true
  }
  if (typeof state.user.payPassword !== 'string') {
    state.user.payPassword = ''
    changed = true
  }
  if (typeof state.user.payFailCount !== 'number') {
    state.user.payFailCount = 0
    changed = true
  }
  if (typeof state.user.payFreezeUntil !== 'number') {
    state.user.payFreezeUntil = 0
    changed = true
  }
  // 动态/关注/主页配置是后加的：老缓存里没有，直接补一份种子，
  // 否则个人主页和动态流在老缓存下永远是空的。
  if (!Array.isArray(state.posts) || !state.posts.length) {
    state.posts = seed().posts
    changed = true
  }
  // 早期版本的 joinedAt 按「分钟」写成 -86400*96，算出来是 2011 年，这里纠正一次
  const fixJoined = (user, minutes) => {
    if (!user) return
    if (!user.joinedAt || String(user.joinedAt).slice(0, 4) < '2020') {
      user.joinedAt = timeOffset(minutes)
      changed = true
    }
  }
  fixJoined(state.user, -1440 * 96)
  ;(state.peers || []).forEach((peer, index) => fixJoined(peer, -1440 * (60 - index * 7)))
  if (!Array.isArray(state.follows)) {
    state.follows = seed().follows
    changed = true
  }
  if (!state.postComments || typeof state.postComments !== 'object') {
    state.postComments = seed().postComments
    changed = true
  }
  if (!state.homepageConfigs || typeof state.homepageConfigs !== 'object') {
    state.homepageConfigs = {}
    changed = true
  }
  if (changed) saveState(state)
  return state
}

export function saveState(state) {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(state))
  } catch (e) {
    // ignore quota errors
  }
}

export function resetState() {
  localStorage.removeItem(STORAGE_KEY)
}

export function buildCard(state, cardType, bizNo) {
  if (Number(cardType) === 1) {
    const demand = state.demands.find((item) => String(item.demandId) === String(bizNo))
    if (!demand) return {}
    return {
      title: demand.title,
      activityType: demand.activityType,
      startTime: demand.startTime,
      locationName: demand.locationName,
      summary: demand.description || ''
    }
  }
  if (Number(cardType) === 2) {
    const transfer = state.transfers.find((item) => String(item.transferNo) === String(bizNo))
    if (!transfer) return {}
    return {
      title: '转账',
      transferNo: transfer.transferNo,
      amount: transfer.amount,
      status: transfer.status,
      remark: transfer.remark,
      delayUntil: transfer.delayUntil
    }
  }
  return {}
}

export { timeOffset }
