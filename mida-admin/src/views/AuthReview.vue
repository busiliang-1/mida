<template>
  <section class="panel">
    <div class="panel-head">
      <div>
        <div class="panel-title">认证审核台</div>
        <div class="panel-desc">
          实名认证自动通过；学籍认证转人工。审核通过会升级用户等级并写入学籍学校，驳回只改记录结论。
        </div>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
    </div>

    <div class="toolbar">
      <div class="toolbar-left">
        <el-select v-model="statusFilter" style="width: 150px" @change="onFilterChange">
          <el-option label="待人工" value="3" />
          <el-option label="已通过" value="1" />
          <el-option label="已驳回" value="2" />
          <el-option label="全部记录" value="all" />
        </el-select>
        <span class="muted">已加载 {{ rows.length }} 条<template v-if="hasMore">（还有更多）</template></span>
      </div>
      <div class="toolbar-right">
        <el-tag effect="plain" type="warning">审核动作幂等：非待人工不可再次审核</el-tag>
      </div>
    </div>

    <el-alert v-if="error" class="error-box" type="error" show-icon :closable="false" :title="error" />

    <el-table v-loading="loading" :data="rows" row-key="recordId" stripe>
      <el-table-column label="记录 ID" min-width="190">
        <template #default="{ row }"><span class="mono">{{ row.recordId }}</span></template>
      </el-table-column>
      <el-table-column label="用户" min-width="190">
        <template #default="{ row }">
          <div class="nick">{{ row.nickname || '未知用户' }}</div>
          <div class="mono muted">{{ row.userId }}</div>
        </template>
      </el-table-column>
      <el-table-column label="认证类型" width="110">
        <template #default="{ row }">{{ authTypeText(row.authType) }}</template>
      </el-table-column>
      <el-table-column label="目标等级" width="95" align="center">
        <template #default="{ row }"><el-tag effect="plain">L{{ row.authLevel }}</el-tag></template>
      </el-table-column>
      <el-table-column label="材料摘要" min-width="150">
        <template #default="{ row }">{{ row.materialDigest || '—' }}</template>
      </el-table-column>
      <el-table-column label="提交时间" width="160">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="verifyTag(row.verifyResult).type" effect="plain">{{ verifyTag(row.verifyResult).text }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          <el-button link type="warning" :disabled="row.verifyResult !== 3" @click="openDetail(row)">审核</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="这个筛选条件下没有认证记录" :image-size="80" />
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
            <div class="panel-title">认证记录详情</div>
            <div class="panel-desc">核验材料和审核动作都在这处理</div>
          </div>
          <button class="side-close" type="button" @click="drawerVisible = false">×</button>
        </header>

        <div class="side-body">
          <template v-if="selected">
            <el-descriptions :column="1" border>
              <el-descriptions-item label="记录 ID"><span class="mono">{{ selected.recordId }}</span></el-descriptions-item>
              <el-descriptions-item label="用户">
                <span class="nick">{{ selected.nickname || '未知用户' }}</span>
                <span class="mono muted">（{{ selected.userId }}）</span>
              </el-descriptions-item>
              <el-descriptions-item label="认证类型">{{ authTypeText(selected.authType) }}</el-descriptions-item>
              <el-descriptions-item label="目标等级">L{{ selected.authLevel }}</el-descriptions-item>
              <el-descriptions-item label="核验渠道">{{ selected.verifyChannel || '—' }}</el-descriptions-item>
              <el-descriptions-item label="材料摘要">{{ selected.materialDigest || '—' }}</el-descriptions-item>
              <el-descriptions-item label="学籍报告号">{{ selected.reportNo || '—' }}</el-descriptions-item>
              <el-descriptions-item label="当前结论">
                <el-tag :type="verifyTag(selected.verifyResult).type" effect="plain">
                  {{ verifyTag(selected.verifyResult).text }}
                </el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="提交时间">{{ formatDateTime(selected.createTime) }}</el-descriptions-item>
            </el-descriptions>

            <div v-if="selected.verifyResult === 3" class="review-form">
              <div class="panel-title" style="font-size: 14px; margin-bottom: 4px">人工审核</div>
              <div class="panel-desc" style="margin-bottom: 14px">
                学籍认证通过时，建议填写学校 ID；驳回原因当前后端仅接收、不落库。
              </div>
              <el-form label-position="top">
                <el-form-item v-if="selected.authType === 2" label="学校 ID（可选）">
                  <el-input-number v-model="reviewForm.schoolId" :min="1" :controls="false" style="width: 100%" placeholder="例如 10001" />
                </el-form-item>
                <el-form-item label="审核备注 / 驳回原因">
                  <el-input
                    v-model="reviewForm.reason"
                    type="textarea"
                    :rows="3"
                    maxlength="120"
                    show-word-limit
                    placeholder="写清材料问题，便于后续追溯"
                  />
                </el-form-item>
              </el-form>

              <div class="drawer-actions">
                <el-button type="danger" plain :loading="reviewing === 2" @click="submitReview(2)">驳回</el-button>
                <el-button type="primary" :loading="reviewing === 1" @click="submitReview(1)">通过并升级</el-button>
              </div>
            </div>
            <el-alert
              v-else
              type="info"
              show-icon
              :closable="false"
              title="该记录已经是终态，无需再次审核"
              style="margin-top: 18px"
            />
          </template>
        </div>
      </aside>
    </div>
  </teleport>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { pageAuthRecords, reviewAuthRecord } from '@/api/admin'
import { formatDateTime } from '@/utils/format'

const loading = ref(false)
const loadingMore = ref(false)
const error = ref('')
const rows = ref([])
const cursor = ref(null)
const hasMore = ref(false)
const pageSize = ref(20)
const statusFilter = ref('3')
const drawerVisible = ref(false)
const selected = ref(null)
const reviewing = ref(0)
const reviewForm = reactive({ schoolId: null, reason: '' })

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

async function fetchPage(reset) {
  const params = { size: pageSize.value }
  if (statusFilter.value !== 'all') params.verifyResult = Number(statusFilter.value)
  if (!reset && cursor.value) params.cursor = cursor.value
  const data = await pageAuthRecords(params)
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
    error.value = e?.status === 403 ? '当前账号没有认证审核权限（mate:auth-record:query）' : e?.message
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
  reviewForm.schoolId = null
  reviewForm.reason = ''
  drawerVisible.value = true
}

async function submitReview(action) {
  if (!selected.value || reviewing.value) return
  if (action === 2 && !reviewForm.reason.trim()) {
    ElMessage.warning('驳回请先写原因')
    return
  }
  const word = action === 1 ? '通过' : '驳回'
  const ok = await ElMessageBox.confirm(
    `确认${word}用户「${selected.value.nickname || selected.value.userId}」的${authTypeText(selected.value.authType)}记录？`,
    `${word}认证`,
    { type: action === 1 ? 'success' : 'warning' }
  ).then(() => true).catch(() => false)
  if (!ok) return

  reviewing.value = action
  try {
    await reviewAuthRecord({
      recordId: selected.value.recordId,
      action,
      reason: reviewForm.reason.trim() || undefined,
      schoolId: action === 1 && selected.value.authType === 2 && reviewForm.schoolId
        ? Number(reviewForm.schoolId)
        : undefined
    })
    ElMessage.success(`已${word}`)
    drawerVisible.value = false
    await load()
  } catch (e) {
    ElMessage.error(e?.message || '审核失败')
  } finally {
    reviewing.value = 0
  }
}

onMounted(load)
</script>

<style scoped>
.nick {
  font-weight: 600;
  color: var(--text);
}

.load-more {
  display: flex;
  justify-content: center;
  margin-top: 18px;
  color: var(--muted);
  font-size: 12px;
}

.review-form {
  margin-top: 22px;
  padding-top: 18px;
  border-top: 1px solid var(--line);
}

.drawer-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 8px;
}
</style>
