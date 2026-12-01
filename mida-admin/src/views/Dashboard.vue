<template>
  <div>
    <el-alert
      v-if="errors.length"
      class="error-box"
      type="warning"
      show-icon
      :closable="false"
      :title="`部分数据加载失败：${errors.join('；')}`"
    />

    <div v-loading="loading" class="stat-grid">
      <div class="stat-card">
        <div class="stat-icon"><el-icon><UserFilled /></el-icon></div>
        <div class="stat-value">{{ stats.authPending }}</div>
        <div class="stat-label">待人工认证</div>
        <router-link class="stat-link" to="/auth-review">去审核 →</router-link>
      </div>
      <div class="stat-card">
        <div class="stat-icon"><el-icon><ChatDotRound /></el-icon></div>
        <div class="stat-value">{{ stats.contentPending }}</div>
        <div class="stat-label">待审内容</div>
        <router-link class="stat-link" to="/content-review">去处置 →</router-link>
      </div>
      <div class="stat-card">
        <div class="stat-icon"><el-icon><Tickets /></el-icon></div>
        <div class="stat-value">{{ stats.demandPending }}</div>
        <div class="stat-label">待审需求</div>
        <router-link class="stat-link" to="/demand-review">去审核 →</router-link>
      </div>
      <div class="stat-card">
        <div class="stat-icon"><el-icon><Warning /></el-icon></div>
        <div class="stat-value">{{ stats.reportPending }}</div>
        <div class="stat-label">待受理举报</div>
        <router-link class="stat-link" to="/reports">去处理 →</router-link>
      </div>
      <div class="stat-card">
        <div class="stat-icon"><el-icon><CircleCheck /></el-icon></div>
        <div class="stat-value">{{ stats.authPassed }}</div>
        <div class="stat-label">已通过认证</div>
        <router-link class="stat-link" to="/auth-review">看记录 →</router-link>
      </div>
    </div>

    <div class="grid-two">
      <section class="panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">最近认证提交</div>
            <div class="panel-desc">按提交时间倒序，优先看“待人工”的学籍认证。</div>
          </div>
          <router-link class="link-btn" to="/auth-review">全部记录</router-link>
        </div>

        <el-empty v-if="!loading && !recentAuth.length" description="还没有认证记录" :image-size="70" />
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

      <section class="panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">待受理举报</div>
            <div class="panel-desc">24 小时内响应，用户类举报处置后会同步拉黑。</div>
          </div>
          <router-link class="link-btn" to="/reports">全部工单</router-link>
        </div>

        <el-empty v-if="!loading && !recentReports.length" description="当前没有待受理举报" :image-size="70" />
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

    <section class="panel" style="margin-top: 16px">
      <div class="panel-head">
        <div>
          <div class="panel-title">内容审核待办</div>
          <div class="panel-desc">动态与评论合并队列，游标分页，不重复不漏。</div>
        </div>
        <router-link class="link-btn" to="/content-review">进入队列</router-link>
      </div>

      <el-empty v-if="!loading && !recentAudit.length" description="当前没有待审内容" :image-size="70" />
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
import { onMounted, reactive, ref } from 'vue'
import {
  ChatDotRound,
  CircleCheck,
  Tickets,
  UserFilled,
  Warning
} from '@element-plus/icons-vue'
import { formatDateTime } from '@/utils/format'
import { pageAuthRecords, pageDemands, pageReports } from '@/api/admin'
import { getAuditQueue } from '@/api/internal'

const loading = ref(false)
const errors = ref([])
const recentAuth = ref([])
const recentReports = ref([])
const recentAudit = ref([])
const stats = reactive({ authPending: 0, contentPending: 0, demandPending: 0, reportPending: 0, authPassed: 0 })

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
  return { 1: '举报用户', 2: '举报需求/动态', 3: '举报会话', 4: '举报转账', 5: '举报二手' }[type] || '其他'
}

function reasonText(type, reason) {
  const maps = {
    1: ['骚扰、辱骂或威胁', '虚假身份或冒充他人', '诱导私下交易、诈骗', '其他违规行为'],
    2: ['虚假活动信息', '内容低俗或违规', '诱导线下交易', '其他违规内容']
  }
  return maps[type]?.[reason - 1] || `理由 #${reason}`
}

async function load() {
  loading.value = true
  errors.value = []
  const tasks = [
    pageAuthRecords({ pageNo: 1, pageSize: 5, verifyResult: 3 }),
    pageAuthRecords({ pageNo: 1, pageSize: 1, verifyResult: 1 }),
    pageReports({ pageNo: 1, pageSize: 5, status: 0 }),
    getAuditQueue({ size: 50 }),
    pageDemands({ pageNo: 1, pageSize: 1, status: 1 })
  ]
  const results = await Promise.allSettled(tasks)

  if (results[0].status === 'fulfilled') {
    stats.authPending = results[0].value.total || 0
    recentAuth.value = results[0].value.list || []
  } else {
    errors.value.push(`认证队列：${results[0].reason?.message || '加载失败'}`)
  }

  if (results[1].status === 'fulfilled') {
    stats.authPassed = results[1].value.total || 0
  } else {
    errors.value.push(`认证统计：${results[1].reason?.message || '加载失败'}`)
  }

  if (results[2].status === 'fulfilled') {
    stats.reportPending = results[2].value.total || 0
    recentReports.value = results[2].value.list || []
  } else {
    errors.value.push(`举报队列：${results[2].reason?.message || '加载失败'}`)
  }

  if (results[3].status === 'fulfilled') {
    const list = results[3].value.list || []
    recentAudit.value = list.slice(0, 4)
    stats.contentPending = list.length + (results[3].value.hasMore ? 50 : 0)
  } else {
    errors.value.push(`内容队列：${results[3].reason?.message || '加载失败'}`)
  }

  if (results[4].status === 'fulfilled') {
    stats.demandPending = results[4].value.total || 0
  } else {
    errors.value.push(`需求队列：${results[4].reason?.message || '加载失败'}`)
  }

  if (recentAuth.value.length === 0) {
    try {
      const all = await pageAuthRecords({ pageNo: 1, pageSize: 5 })
      recentAuth.value = all.list || []
    } catch {
      // keep auth section empty
    }
  }

  loading.value = false
}

onMounted(load)
</script>
