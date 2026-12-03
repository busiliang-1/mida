<template>
  <section class="panel">
    <div class="panel-head">
      <div>
        <div class="panel-title">举报工单</div>
        <div class="panel-desc">
          待受理工单 24 小时内处置。查实时如果举报对象是用户，后端会自动把该用户加入黑名单。
        </div>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
    </div>

    <div class="toolbar">
      <div class="toolbar-left">
        <el-select v-model="statusFilter" style="width: 140px" @change="onFilterChange">
          <el-option label="待受理" value="0" />
          <el-option label="处理中" value="1" />
          <el-option label="已处置" value="2" />
          <el-option label="已驳回" value="3" />
          <el-option label="全部工单" value="all" />
        </el-select>
        <el-select v-model="targetFilter" style="width: 150px" @change="onFilterChange">
          <el-option label="全部举报对象" value="all" />
          <el-option label="用户" value="1" />
          <el-option label="动态" value="2" />
          <el-option label="会话" value="3" />
          <el-option label="转账" value="4" />
          <el-option label="二手商品" value="5" />
          <el-option label="搭子需求" value="6" />
        </el-select>
        <span class="muted">已加载 {{ rows.length }} 条<template v-if="hasMore">（还有更多）</template></span>
      </div>
      <div class="toolbar-right">
        <el-tag effect="plain" type="warning">举报查实 → 自动拉黑用户</el-tag>
      </div>
    </div>

    <el-alert v-if="error" class="error-box" type="error" show-icon :closable="false" :title="error" />

    <el-table v-loading="loading" :data="rows" row-key="reportId" stripe>
      <el-table-column label="工单 ID" min-width="190">
        <template #default="{ row }"><span class="mono">{{ row.reportId }}</span></template>
      </el-table-column>
      <el-table-column label="举报人" min-width="150">
        <template #default="{ row }">
          <div class="nick">{{ row.reporterNickname || '未知用户' }}</div>
          <div class="mono muted">{{ row.reporterId }}</div>
        </template>
      </el-table-column>
      <el-table-column label="举报对象与内容" min-width="300">
        <template #default="{ row }">
          <div class="target-line">
            <el-tag size="small" effect="plain">{{ targetTypeText(row.targetType) }}</el-tag>
            <span class="mono muted">#{{ row.targetId }}</span>
          </div>
          <div class="content-preview">{{ row.targetSummary || '—' }}</div>
          <div v-if="row.targetOwnerNickname" class="owner-line">
            被举报人：{{ row.targetOwnerNickname }}
            <span class="mono muted">{{ row.targetOwnerId }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="理由" min-width="170">
        <template #default="{ row }">{{ reasonText(row.targetType, row.reason) }}</template>
      </el-table-column>
      <el-table-column label="证据" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">{{ row.evidenceRef || '—' }}</template>
      </el-table-column>
      <el-table-column label="截止时间" width="160">
        <template #default="{ row }">
          <span :class="{ overdue: isOverdue(row) }">{{ formatDateTime(row.deadlineAt) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="reportTag(row.status).type" effect="plain">{{ reportTag(row.status).text }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          <el-button
            link
            type="warning"
            :disabled="row.status === 2 || row.status === 3"
            @click="openDetail(row)"
          >
            处置
          </el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="这个筛选条件下没有举报工单" :image-size="80" />
      </template>
    </el-table>

    <div class="load-more">
      <el-button v-if="hasMore" :loading="loadingMore" plain @click="loadMore">加载更多</el-button>
      <span v-else-if="rows.length" class="muted">没有更多了</span>
    </div>

  </section>

  <teleport to="body">
    <div v-if="drawerVisible" class="side-mask" @click.self="drawerVisible = false">
      <aside class="side-panel">
        <header class="side-head">
          <div>
            <div class="panel-title">举报工单详情</div>
            <div class="panel-desc">核查对象、证据和 SLA 后再处置</div>
          </div>
          <button class="side-close" type="button" @click="drawerVisible = false">×</button>
        </header>

        <div class="side-body">
          <template v-if="selected">
            <el-descriptions :column="1" border>
              <el-descriptions-item label="工单 ID"><span class="mono">{{ selected.reportId }}</span></el-descriptions-item>
              <el-descriptions-item label="举报人">
                <span class="nick">{{ selected.reporterNickname || '未知用户' }}</span>
                <span class="mono muted">（{{ selected.reporterId }}）</span>
              </el-descriptions-item>
              <el-descriptions-item label="举报对象">{{ targetTypeText(selected.targetType) }}</el-descriptions-item>
              <el-descriptions-item label="被举报人">
                <template v-if="selected.targetOwnerNickname">
                  <span class="nick">{{ selected.targetOwnerNickname }}</span>
                  <span class="mono muted">（{{ selected.targetOwnerId }}）</span>
                </template>
                <span v-else class="muted">—</span>
              </el-descriptions-item>
              <el-descriptions-item label="举报内容">
                <div class="content-box">{{ selected.targetSummary || '—' }}</div>
              </el-descriptions-item>
              <el-descriptions-item label="对象 ID"><span class="mono">{{ selected.targetId }}</span></el-descriptions-item>
              <el-descriptions-item label="举报理由">{{ reasonText(selected.targetType, selected.reason) }}</el-descriptions-item>
              <el-descriptions-item label="证据引用">{{ selected.evidenceRef || '—' }}</el-descriptions-item>
              <el-descriptions-item label="提交时间">{{ formatDateTime(selected.createTime) }}</el-descriptions-item>
              <el-descriptions-item label="截止时间">
                <span :class="{ overdue: isOverdue(selected) }">{{ formatDateTime(selected.deadlineAt) }}</span>
              </el-descriptions-item>
              <el-descriptions-item label="当前状态">
                <el-tag :type="reportTag(selected.status).type" effect="plain">{{ reportTag(selected.status).text }}</el-tag>
              </el-descriptions-item>
            </el-descriptions>

            <div v-if="selected.status !== 2 && selected.status !== 3" class="drawer-actions">
              <el-button type="danger" plain :loading="reviewing === 2" @click="review(2)">驳回举报</el-button>
              <el-button type="primary" :loading="reviewing === 1" @click="review(1)">查实处置</el-button>
            </div>
            <el-alert
              v-else
              type="info"
              show-icon
              :closable="false"
              title="该工单已是终态，不需要再次处理"
              style="margin-top: 18px"
            />
          </template>
        </div>
      </aside>
    </div>
  </teleport>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { pageReports, reviewReport } from '@/api/admin'
import { formatDateTime } from '@/utils/format'

const loading = ref(false)
const loadingMore = ref(false)
const error = ref('')
const rows = ref([])
const cursor = ref(null)
const hasMore = ref(false)
const pageSize = ref(20)
const statusFilter = ref('0')
const targetFilter = ref('all')
const drawerVisible = ref(false)
const selected = ref(null)
const reviewing = ref(0)

function targetTypeText(type) {
  return {
    1: '用户',
    2: '动态',
    3: '会话',
    4: '转账',
    5: '二手商品',
    6: '搭子需求'
  }[type] || '其他'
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

function reportTag(status) {
  return {
    0: { text: '待受理', type: 'warning' },
    1: { text: '处理中', type: 'primary' },
    2: { text: '已处置', type: 'success' },
    3: { text: '已驳回', type: 'info' }
  }[status] || { text: '未知', type: 'info' }
}

function isOverdue(row) {
  if (!row?.deadlineAt || row.status === 2 || row.status === 3) return false
  const date = new Date(String(row.deadlineAt).replace(/-/g, '/'))
  return !Number.isNaN(date.getTime()) && date.getTime() < Date.now()
}

async function fetchPage(reset) {
  const params = { size: pageSize.value }
  if (statusFilter.value !== 'all') params.status = Number(statusFilter.value)
  if (targetFilter.value !== 'all') params.targetType = Number(targetFilter.value)
  if (!reset && cursor.value) params.cursor = cursor.value
  const data = await pageReports(params)
  const list = data?.list || []
  rows.value = reset ? list : [...rows.value, ...list]
  cursor.value = data?.nextCursor || null
  hasMore.value = Boolean(data?.hasMore)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    await fetchPage(true)
  } catch (e) {
    rows.value = []
    cursor.value = null
    hasMore.value = false
    error.value = e?.status === 403 ? '当前账号没有举报工单权限（mate:risk:query）' : e?.message
  } finally {
    loading.value = false
  }
}

async function loadMore() {
  if (!hasMore.value || loadingMore.value) return
  loadingMore.value = true
  try {
    await fetchPage(false)
  } catch (e) {
    ElMessage.error(e?.message || '加载更多失败')
  } finally {
    loadingMore.value = false
  }
}

function onFilterChange() {
  load()
}

function openDetail(row) {
  selected.value = row
  drawerVisible.value = true
}

async function review(action) {
  if (!selected.value || reviewing.value) return
  const word = action === 1 ? '查实处置' : '驳回'
  const tip = action === 1 && selected.value.targetType === 1
    ? '该举报对象是用户，处置后会自动拉黑该用户。'
    : `确认${word}工单 #${selected.value.reportId}？`
  const ok = await ElMessageBox.confirm(tip, `${word}举报`, {
    type: action === 1 ? 'warning' : 'info'
  }).then(() => true).catch(() => false)
  if (!ok) return

  reviewing.value = action
  try {
    await reviewReport({ reportId: selected.value.reportId, action })
    ElMessage.success(`已${word}`)
    drawerVisible.value = false
    await load()
  } catch (e) {
    ElMessage.error(e?.message || '工单处置失败')
  } finally {
    reviewing.value = 0
  }
}

onMounted(load)
</script>

<style scoped>
.load-more {
  display: flex;
  justify-content: center;
  margin-top: 18px;
  color: var(--muted);
  font-size: 12px;
}

.overdue {
  color: var(--danger);
  font-weight: 600;
}

.nick {
  font-weight: 600;
  color: var(--text);
}

.target-line {
  display: flex;
  align-items: center;
  gap: 8px;
}

.content-preview {
  margin-top: 6px;
  color: var(--text);
  line-height: 1.5;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.owner-line {
  margin-top: 4px;
  font-size: 12px;
  color: var(--muted);
}

.content-box {
  white-space: pre-wrap;
  word-break: break-word;
  line-height: 1.7;
  color: var(--text);
}

.drawer-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 22px;
  padding-top: 18px;
  border-top: 1px solid var(--line);
}
</style>
