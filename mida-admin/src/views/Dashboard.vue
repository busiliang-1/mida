<template>
  <div>
    <div class="board-bar">
      <div class="muted">当前待办数量，数字带「+」表示还有更多</div>
      <div class="board-bar-right">
        <span class="muted">{{ updatedAt ? `更新于 ${updatedAt}` : '还没有取到数据' }}</span>
        <el-button size="small" :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
      </div>
    </div>

    <el-alert
      v-if="errors.length"
      class="error-box"
      type="warning"
      show-icon
      :closable="false"
      title="有模块没加载出来，其余数据正常展示"
    >
      <div v-for="item in errors" :key="item.label" class="error-line">
        {{ item.label }}：{{ item.message }}
      </div>
    </el-alert>

    <div v-loading="loading" class="stat-grid">
      <div v-if="!denied.auth" class="stat-card">
        <div class="stat-icon"><el-icon><UserFilled /></el-icon></div>
        <div class="stat-value">{{ stats.authPending }}</div>
        <div class="stat-label">待人工认证</div>
        <router-link class="stat-link" to="/auth-review">去审核 →</router-link>
      </div>
      <div v-if="!denied.audit" class="stat-card">
        <div class="stat-icon"><el-icon><ChatDotRound /></el-icon></div>
        <div class="stat-value">{{ stats.contentPending }}</div>
        <div class="stat-label">待审内容</div>
        <router-link class="stat-link" to="/content-review">去处置 →</router-link>
      </div>
      <div v-if="!denied.demand" class="stat-card">
        <div class="stat-icon"><el-icon><Tickets /></el-icon></div>
        <div class="stat-value">{{ stats.demandPending }}</div>
        <div class="stat-label">待审需求</div>
        <router-link class="stat-link" to="/demand-review">去审核 →</router-link>
      </div>
      <div v-if="!denied.report" class="stat-card">
        <div class="stat-icon"><el-icon><Warning /></el-icon></div>
        <div class="stat-value">{{ stats.reportPending }}</div>
        <div class="stat-label">待受理举报</div>
        <router-link class="stat-link" to="/reports">去处理 →</router-link>
      </div>
      <div v-if="!denied.auth" class="stat-card">
        <div class="stat-icon"><el-icon><CircleCheck /></el-icon></div>
        <div class="stat-value">{{ stats.authPassed }}</div>
        <div class="stat-label">已通过认证</div>
        <router-link class="stat-link" to="/auth-review">看记录 →</router-link>
      </div>
    </div>

    <div v-if="!allVisible" class="muted scope-line">
      当前角色可查看：{{ scopeText }}
    </div>

    <div v-if="!denied.auth || !denied.report" class="grid-two">
      <section v-if="!denied.auth" class="panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">最近认证提交</div>
            <div class="panel-desc">按提交时间倒序，优先看“待人工”的学籍认证。</div>
          </div>
          <router-link class="link-btn" to="/auth-review">全部记录</router-link>
        </div>

        <el-empty v-if="!loading && !recentAuth.length"  :image-size="70" />
        <div v-else>
          <div v-for="item in recentAuth" :key="item.recordId" class="list-item">
            <div class="list-main">
              <div class="list-title">
                用户 {{ item.userId }} · {{ authTypeText(item.authType) }}
                <el-tag size="small" :type="verifyTag(item.verifyResult).type" effect="plain">
                  {{ verifyTag(item.verifyResult).text }}
                </el-tag>
              </div>
              <div class="list-sub">
                目标 L{{ item.authLevel }} · 材料摘要 {{ item.materialDigest || '—' }} · {{ formatDateTime(item.createTime) }}
              </div>
            </div>
            <router-link class="link-btn" to="/auth-review">查看</router-link>
          </div>
        </div>
      </section>

      <section v-if="!denied.report" class="panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">待受理举报</div>
            <div class="panel-desc">24 小时内响应，用户类举报处置后会同步拉黑。</div>
          </div>
          <router-link class="link-btn" to="/reports">全部工单</router-link>
        </div>

        <el-empty v-if="!loading && !recentReports.length" :description="'当前没有待受理举报'" :image-size="70" />
        <div v-else>
          <div v-for="item in recentReports" :key="item.reportId" class="list-item">
            <div class="list-main">
              <div class="list-title">#{{ item.reportId }} · {{ targetTypeText(item.targetType) }}</div>
              <div class="list-sub">
                {{ reasonText(item.targetType, item.reason) }} · 截止 {{ formatDateTime(item.deadlineAt) }}
              </div>
            </div>
            <router-link class="link-btn" to="/reports">处置</router-link>
          </div>
        </div>
      </section>
    </div>

    <section v-if="!denied.audit" class="panel" style="margin-top: 16px">
      <div class="panel-head">
        <div>
          <div class="panel-title">内容审核待办</div>
          <div class="panel-desc">动态与评论合并队列，游标分页，不重复不漏。</div>
        </div>
        <router-link class="link-btn" to="/content-review">进入队列</router-link>
      </div>

      <el-empty v-if="!loading && !recentAudit.length" :description="'当前没有待审内容'" :image-size="70" />
      <div v-else>
        <div v-for="item in recentAudit" :key="`${item.bizType}-${item.bizId}`" class="list-item">
          <div class="list-main">
            <div class="list-title">
              {{ item.bizType === 'post' ? '动态' : '评论' }}
              <span class="mono muted">#{{ item.bizId }}</span>
            </div>
            <div class="list-sub">{{ item.content || '无内容' }}</div>
          </div>
          <el-tag size="small" type="warning" effect="plain">{{ auditStatusText(item.auditStatus) }}</el-tag>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import {
  ChatDotRound,
  CircleCheck,
  Refresh,
  Tickets,
  UserFilled,
  Warning
} from '@element-plus/icons-vue'
import { formatDateTime } from '@/utils/format'
import { pageAuthRecords, pageDemands, pageReports } from '@/api/admin'
import { getAuditQueue } from '@/api/internal'

const loading = ref(false)
const updatedAt = ref('')
const errors = ref([])
const failed = reactive({ auth: false, report: false, audit: false, demand: false })
const denied = reactive({ auth: false, report: false, audit: false, demand: false })
const recentAuth = ref([])
const recentReports = ref([])
const recentAudit = ref([])
const stats = reactive({ authPending: '0', contentPending: '0', demandPending: '0', reportPending: '0', authPassed: '0' })

/** 按实际可读模块告诉运营“你能看哪些”，比一堆报错干净 */
const scopeText = computed(() => {
  const items = [
    ['auth', '认证审核'],
    ['audit', '内容审核'],
    ['demand', '需求审核'],
    ['report', '举报工单']
  ]
  const allowed = items.filter(([key]) => !denied[key]).map(([, label]) => label)
  return allowed.length ? allowed.join(' · ') : '暂无模块权限，请联系超级管理员'
})

/** 四个模块全都能看时（超级管理员），没必要再提示“你能看哪些” */
const allVisible = computed(() => !denied.auth && !denied.report && !denied.audit && !denied.demand)

/** 游标接口拿不到总数：满页且有下一页就显示 “N+” */
function countText(count, hasMore) {
  return hasMore ? `${count}+` : String(count)
}

function authTypeText(type) {
  return type === 2 ? '学籍认证' : '实名认证'
}

function verifyTag(result) {
  return {
    1: { text: '已通过', type: 'success' },
    2: { text: '已驳回', type: 'danger' },
    3: { text: '待人工', type: 'warning' }
  }[result] || { text: '未知', type: 'info' }
}

function auditStatusText(status) {
  return { 0: '待审', 1: '已通过', 2: '已驳回', 3: '转人工' }[status] || '未知'
}

function targetTypeText(type) {
  return {
    1: '举报用户',
    2: '举报动态',
    3: '举报会话',
    4: '举报转账',
    5: '举报二手商品',
    6: '举报搭子需求'
  }[type] || '其他举报'
}

const REASON_MAP = {
  1: ['骚扰、辱骂或威胁', '虚假身份或冒充他人', '诱导私下交易、诈骗', '其他违规行为'],
  2: ['虚假信息或造谣', '内容低俗或违规', '广告、引流或诱导交易', '其他违规内容'],
  3: ['发送骚扰或广告信息', '欺诈、诱导转账', '泄露他人隐私', '其他违规行为'],
  4: ['收款方欺诈', '金额或用途不符', '被诱导转账', '其他问题'],
  5: ['虚假商品信息', '违禁品或假冒商品', '诱导私下交易、诈骗', '其他违规内容'],
  6: ['虚假活动信息', '内容低俗或违规', '诱导线下交易', '其他违规内容']
}

function reasonText(type, reason) {
  return REASON_MAP[type]?.[reason - 1] || `理由 #${reason}`
}

function pushError(label, e, key) {
  // 403 不是“加载失败”，是当前角色没有这个模块：直接隐藏对应模块，不报错
  if (e?.status === 403 || e?.code === 403) {
    if (key) denied[key] = true
    return
  }
  const message = e?.message || '加载失败'
  errors.value.push({ label, message })
}

async function load() {
  loading.value = true
  errors.value = []
  failed.auth = failed.report = failed.audit = failed.demand = false
  denied.auth = denied.report = denied.audit = denied.demand = false

  const size = 50
  const tasks = [
    pageAuthRecords({ size, verifyResult: 3 }),
    pageAuthRecords({ size: 1, verifyResult: 1 }),
    pageReports({ size, status: 0 }),
    getAuditQueue({ size }),
    pageDemands({ pageNo: 1, pageSize: 1, status: 1 })
  ]
  const results = await Promise.allSettled(tasks)

  if (results[0].status === 'fulfilled') {
    const data = results[0].value || {}
    recentAuth.value = (data.list || []).slice(0, 5)
    stats.authPending = countText(data.list?.length || 0, data.hasMore)
  } else {
    failed.auth = true
    pushError('认证队列', results[0].reason, 'auth')
  }

  if (results[1].status === 'fulfilled') {
    const data = results[1].value || {}
    stats.authPassed = countText(data.list?.length || 0, data.hasMore)
  } else {
    pushError('认证统计', results[1].reason, 'auth')
  }

  if (results[2].status === 'fulfilled') {
    const data = results[2].value || {}
    recentReports.value = (data.list || []).slice(0, 5)
    stats.reportPending = countText(data.list?.length || 0, data.hasMore)
  } else {
    failed.report = true
    pushError('举报队列', results[2].reason, 'report')
  }

  if (results[3].status === 'fulfilled') {
    const data = results[3].value || {}
    const list = data.list || []
    recentAudit.value = list.slice(0, 4)
    stats.contentPending = countText(list.length, data.hasMore)
  } else {
    failed.audit = true
    pushError('内容队列', results[3].reason, 'audit')
  }

  if (results[4].status === 'fulfilled') {
    stats.demandPending = String(results[4].value?.total || 0)
  } else {
    failed.demand = true
    pushError('需求队列', results[4].reason, 'demand')
  }

  // 待人工为空时退回「全部记录」，避免首页空着
  if (!failed.auth && !denied.auth && recentAuth.value.length === 0) {
    try {
      const all = await pageAuthRecords({ size: 5 })
      recentAuth.value = all?.list || []
    } catch {
      // 保持空列表
    }
  }

  updatedAt.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
  loading.value = false
}

/** 演示时不必手动点刷新：60 秒自动拉一次，和侧边栏角标一个节奏 */
const AUTO_REFRESH_MS = 60000
let autoTimer = null

function autoLoad() {
  // 上一轮还没回来就跳过，避免慢接口堆请求
  if (loading.value) return
  load()
}

onMounted(() => {
  load()
  autoTimer = setInterval(autoLoad, AUTO_REFRESH_MS)
})

onUnmounted(() => {
  if (autoTimer) {
    clearInterval(autoTimer)
    autoTimer = null
  }
})
</script>

<style scoped>
.board-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
  font-size: 12px;
}

.board-bar-right {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12px;
}

.scope-line {
  font-size: 12px;
  margin: -2px 0 14px;
  color: #9ca3af;
}

.grid-two:has(> section:only-child) {
  grid-template-columns: 1fr;
}

.error-line {
  font-size: 12px;
  line-height: 1.7;
}
</style>


