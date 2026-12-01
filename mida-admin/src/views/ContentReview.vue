<template>
  <section class="panel">
    <div class="panel-head">
      <div>
        <div class="panel-title">内容审核队列</div>
        <div class="panel-desc">
          动态和评论合并查询，按业务 ID 倒序游标翻页。通过即对外可见，驳回则保留驳回状态。
        </div>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="reload">刷新</el-button>
    </div>

    <div class="toolbar">
      <div class="toolbar-left">
        <el-select v-model="statusFilter" style="width: 150px" @change="reload">
          <el-option label="待审 + 转人工" value="all" />
          <el-option label="仅待审" value="0" />
          <el-option label="仅转人工" value="3" />
        </el-select>
        <span class="muted">已加载 {{ items.length }} 条</span>
      </div>
      <div class="toolbar-right">
        <el-tag effect="plain" type="info">内部接口 · X-Internal-Token</el-tag>
      </div>
    </div>

    <el-alert v-if="error" class="error-box" type="error" show-icon :closable="false" :title="error" />

    <div v-loading="loading && !items.length">
      <el-empty v-if="!loading && !items.length" class="empty-box" description="这个筛选条件下没有待审内容" :image-size="80" />
      <div v-for="item in items" :key="`${item.bizType}-${item.bizId}`" class="audit-card">
        <div class="audit-card-top">
          <div>
            <el-tag :type="item.bizType === 'post' ? 'primary' : 'success'" effect="plain">
              {{ item.bizType === 'post' ? '动态' : '评论' }}
            </el-tag>
            <span class="mono muted" style="margin-left: 8px">#{{ item.bizId }}</span>
          </div>
          <el-tag size="small" type="warning" effect="plain">{{ auditStatusText(item.auditStatus) }}</el-tag>
        </div>

        <div class="audit-card-content">{{ item.content || '（无文本内容）' }}</div>
        <div class="audit-meta">
          <span>发布用户 <span class="mono">{{ item.userId }}</span></span>
          <span>提交时间 {{ formatDateTime(item.createTime) }}</span>
        </div>

        <div class="audit-actions">
          <el-button size="small" type="danger" plain :loading="disposing === `${item.bizType}-${item.bizId}-2`" @click="dispose(item, 2)">
            驳回
          </el-button>
          <el-button size="small" type="primary" :loading="disposing === `${item.bizType}-${item.bizId}-1`" @click="dispose(item, 1)">
            通过
          </el-button>
        </div>
      </div>
    </div>

    <div v-if="items.length" class="load-more">
      <el-button v-if="hasMore" :loading="loadingMore" plain @click="loadMore">加载更多</el-button>
      <span v-else class="muted">没有更多了</span>
    </div>
  </section>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { disposeAuditItem, getAuditQueue } from '@/api/internal'
import { formatDateTime } from '@/utils/format'

const loading = ref(false)
const loadingMore = ref(false)
const error = ref('')
const items = ref([])
const cursor = ref(null)
const hasMore = ref(false)
const statusFilter = ref('all')
const disposing = ref('')

function auditStatusText(status) {
  return { 0: '待审', 1: '已通过', 2: '已驳回', 3: '转人工' }[status] || '未知'
}

async function fetchQueue(reset) {
  const params = { size: 20 }
  if (statusFilter.value !== 'all') params.status = Number(statusFilter.value)
  if (!reset && cursor.value) params.cursor = cursor.value
  const data = await getAuditQueue(params)
  const list = data?.list || []
  items.value = reset ? list : [...items.value, ...list]
  cursor.value = data?.nextCursor || null
  hasMore.value = Boolean(data?.hasMore)
}

async function reload() {
  loading.value = true
  error.value = ''
  try {
    await fetchQueue(true)
  } catch (e) {
    items.value = []
    error.value = e?.message || '内容审核队列加载失败'
  } finally {
    loading.value = false
  }
}

async function loadMore() {
  if (!hasMore.value || loadingMore.value) return
  loadingMore.value = true
  try {
    await fetchQueue(false)
  } catch (e) {
    ElMessage.error(e?.message || '加载更多失败')
  } finally {
    loadingMore.value = false
  }
}

async function dispose(item, action) {
  const key = `${item.bizType}-${item.bizId}-${action}`
  const word = action === 1 ? '通过' : '驳回'
  const ok = await ElMessageBox.confirm(
    `确认${word}这条${item.bizType === 'post' ? '动态' : '评论'}？`,
    `${word}内容`,
    { type: action === 1 ? 'success' : 'warning' }
  ).then(() => true).catch(() => false)
  if (!ok) return

  disposing.value = key
  try {
    await disposeAuditItem({ bizType: item.bizType, bizId: item.bizId, action })
    ElMessage.success(`已${word}`)
    items.value = items.value.filter((row) => !(row.bizType === item.bizType && String(row.bizId) === String(item.bizId)))
    if (!items.value.length && hasMore.value) await reload()
  } catch (e) {
    ElMessage.error(e?.message || `${word}失败`)
  } finally {
    disposing.value = ''
  }
}

onMounted(reload)
</script>

<style scoped>
.load-more {
  display: flex;
  justify-content: center;
  margin-top: 18px;
  color: var(--muted);
  font-size: 12px;
}
</style>
