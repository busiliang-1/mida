<template>
  <section class="panel">
    <div class="panel-head">
      <div>
        <div class="panel-title">需求审核台</div>
        <div class="panel-desc">
          A2 发布的需求先进入“审核中”。通过后变成“招募中”并在广场展示，驳回则关闭。
        </div>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
    </div>

    <div class="toolbar">
      <div class="toolbar-left">
        <el-select v-model="statusFilter" style="width: 150px" @change="onFilterChange">
          <el-option label="待审核" value="1" />
          <el-option label="招募中" value="2" />
          <el-option label="已关闭" value="6" />
          <el-option label="全部需求" value="all" />
        </el-select>
        <span class="muted">共 {{ total }} 条</span>
      </div>
      <div class="toolbar-right">
        <el-tag effect="plain" type="warning">审核中仅本人可见，通过后才进广场</el-tag>
      </div>
    </div>

    <el-alert v-if="error" class="error-box" type="error" show-icon :closable="false" :title="error" />

    <el-table v-loading="loading" :data="rows" row-key="demandId" stripe>
      <el-table-column label="需求 ID" min-width="190">
        <template #default="{ row }"><span class="mono">{{ row.demandId }}</span></template>
      </el-table-column>
      <el-table-column label="发布人" min-width="180">
        <template #default="{ row }">
          <div class="nick">{{ row.publisherNickname || '未知用户' }}</div>
          <div class="mono muted">{{ row.publisherId }}</div>
        </template>
      </el-table-column>
      <el-table-column label="标题" min-width="220" show-overflow-tooltip>
        <template #default="{ row }">{{ row.title }}</template>
      </el-table-column>
      <el-table-column label="类型" width="90">
        <template #default="{ row }">{{ row.activityType }}</template>
      </el-table-column>
      <el-table-column label="活动时间" width="160">
        <template #default="{ row }">{{ formatDateTime(row.startTime) }}</template>
      </el-table-column>
      <el-table-column label="地点" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">{{ row.locationName }}</template>
      </el-table-column>
      <el-table-column label="人数" width="80" align="center">
        <template #default="{ row }">{{ row.joinedCount || 1 }}/{{ row.needCount }}</template>
      </el-table-column>
      <el-table-column label="提交时间" width="160">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="statusTag(row.status).type" effect="plain">{{ statusTag(row.status).text }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="250" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          <el-button link type="warning" :disabled="row.status !== 1" @click="openDetail(row)">审核</el-button>
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" @click="removeDemand(row)">删除</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="这个筛选条件下没有需求" :image-size="80" />
      </template>
    </el-table>

    <div class="pagination">
      <el-pagination
        v-model:current-page="pageNo"
        v-model:page-size="pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        background
        @current-change="load"
        @size-change="onSizeChange"
      />
    </div>
  </section>

  <teleport to="body">
    <div v-if="drawerVisible" class="side-mask" @click.self="drawerVisible = false">
      <aside class="side-panel">
        <header class="side-head">
          <div>
            <div class="panel-title">需求详情</div>
            <div class="panel-desc">核对活动信息后再决定通过或驳回</div>
          </div>
          <button class="side-close" type="button" @click="drawerVisible = false">×</button>
        </header>

        <div class="side-body">
          <template v-if="selected">
            <el-descriptions :column="1" border>
              <el-descriptions-item label="需求 ID"><span class="mono">{{ selected.demandId }}</span></el-descriptions-item>
              <el-descriptions-item label="发布人">
                <span class="nick">{{ selected.publisherNickname || '未知用户' }}</span>
                <span class="mono muted">（{{ selected.publisherId }}）</span>
              </el-descriptions-item>
              <el-descriptions-item label="标题">{{ selected.title }}</el-descriptions-item>
              <el-descriptions-item label="活动类型">{{ selected.activityType }}</el-descriptions-item>
              <el-descriptions-item label="开始时间">{{ formatDateTime(selected.startTime) }}</el-descriptions-item>
              <el-descriptions-item label="结束时间">{{ formatDateTime(selected.endTime) }}</el-descriptions-item>
              <el-descriptions-item label="活动地点">{{ selected.locationName }}</el-descriptions-item>
              <el-descriptions-item label="人数">{{ selected.joinedCount || 1 }} / {{ selected.needCount }}</el-descriptions-item>
              <el-descriptions-item label="性别限制">{{ genderText(selected.genderLimit) }}</el-descriptions-item>
              <el-descriptions-item label="报名门槛">L{{ selected.authLimit || 1 }}</el-descriptions-item>
              <el-descriptions-item label="费用方式">{{ feeText(selected.feeMode) }}</el-descriptions-item>
              <el-descriptions-item label="提交时间">{{ formatDateTime(selected.createTime) }}</el-descriptions-item>
              <el-descriptions-item label="当前状态">
                <el-tag :type="statusTag(selected.status).type" effect="plain">{{ statusTag(selected.status).text }}</el-tag>
              </el-descriptions-item>
            </el-descriptions>

            <div v-if="selected.description" class="detail-note">
              <div class="detail-note__title">详细说明</div>
              <div class="detail-note__body">{{ selected.description }}</div>
            </div>

            <div v-if="selected.status === 1 && !confirming" class="drawer-actions">
              <el-button type="danger" plain :disabled="reviewing > 0" @click="confirming = 2">驳回并关闭</el-button>
              <el-button type="primary" :disabled="reviewing > 0" @click="confirming = 1">通过并招募</el-button>
            </div>
            <div v-if="selected.status === 1 && confirming" class="review-confirm">
              <div class="review-confirm__text">
                {{ confirming === 1 ? '通过后需求会进入招募中，并在 A2 广场展示。' : '驳回后需求会直接关闭，不再展示。驳回原因会显示给发布者。' }}
              </div>
              <el-input
                v-if="confirming === 2"
                v-model="auditRemark"
                type="textarea"
                :rows="2"
                maxlength="200"
                show-word-limit
                placeholder="驳回原因，例如：活动信息不完整 / 含联系方式引导站外交易"
                style="margin-top: 10px"
              />
              <div class="review-confirm__actions">
                <el-button :disabled="reviewing > 0" @click="confirming = 0">取消</el-button>
                <el-button
                  :type="confirming === 1 ? 'primary' : 'danger'"
                  :loading="reviewing === confirming"
                  @click="review(confirming)"
                >
                  {{ confirming === 1 ? '确定通过' : '确定驳回' }}
                </el-button>
              </div>
            </div>
            <el-alert
              v-if="selected.status !== 1"
              type="info"
              show-icon
              :closable="false"
              title="该需求不是待审核状态，不需要再次处置"
              style="margin-top: 18px"
            />
          </template>
        </div>
      </aside>
    </div>
  </teleport>

  <teleport to="body">
    <div v-if="editVisible" class="modal-mask" @click.self="editVisible = false">
      <div class="modal-card">
        <header class="modal-head">
          <div>
            <div class="panel-title">编辑需求</div>
            <div class="panel-desc">运营兜底：改错字、改时间、强制改状态都可以，改完用户端立即生效</div>
          </div>
          <button class="side-close" type="button" @click="editVisible = false">×</button>
        </header>

        <div class="modal-body">
          <el-form label-position="top">
            <el-form-item label="需求 ID">
              <el-input :model-value="editForm.demandId" disabled />
            </el-form-item>
            <el-form-item label="标题">
              <el-input v-model="editForm.title" maxlength="60" show-word-limit />
            </el-form-item>
            <el-form-item label="活动地点">
              <el-input v-model="editForm.locationName" maxlength="60" />
            </el-form-item>
            <el-form-item label="开始时间">
              <el-date-picker
                v-model="editForm.startTime"
                type="datetime"
                value-format="YYYY-MM-DDTHH:mm:ss"
                style="width: 100%"
              />
            </el-form-item>
            <el-form-item label="结束时间">
              <el-date-picker
                v-model="editForm.endTime"
                type="datetime"
                value-format="YYYY-MM-DDTHH:mm:ss"
                style="width: 100%"
              />
            </el-form-item>
            <el-form-item label="需要人数">
              <el-input-number v-model="editForm.needCount" :min="2" :max="99" style="width: 100%" />
            </el-form-item>
            <el-form-item label="状态">
              <el-select v-model="editForm.status" style="width: 100%">
                <el-option label="草稿" :value="0" />
                <el-option label="审核中" :value="1" />
                <el-option label="招募中" :value="2" />
                <el-option label="已成团" :value="3" />
                <el-option label="进行中" :value="4" />
                <el-option label="已结束" :value="5" />
                <el-option label="已关闭" :value="6" />
              </el-select>
            </el-form-item>
            <el-form-item label="详细说明">
              <el-input v-model="editForm.description" type="textarea" :rows="3" maxlength="500" show-word-limit />
            </el-form-item>
          </el-form>
        </div>

        <footer class="modal-foot">
          <el-button @click="editVisible = false">取消</el-button>
          <el-button type="primary" :loading="savingEdit" @click="submitEdit">保存</el-button>
        </footer>
      </div>
    </div>
  </teleport>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { pageDemands, reviewDemand, updateDemandByAdmin, deleteDemandByAdmin } from '@/api/admin'
import { formatDateTime } from '@/utils/format'

const loading = ref(false)
const error = ref('')
const rows = ref([])
const total = ref(0)
const pageNo = ref(1)
const pageSize = ref(10)
const statusFilter = ref('1')
const drawerVisible = ref(false)
const selected = ref(null)
const confirming = ref(0)
const auditRemark = ref('')
const reviewing = ref(0)

function statusTag(status) {
  return {
    0: { text: '草稿', type: 'info' },
    1: { text: '待审核', type: 'warning' },
    2: { text: '招募中', type: 'success' },
    3: { text: '已成团', type: 'success' },
    4: { text: '进行中', type: 'primary' },
    5: { text: '已结束', type: 'info' },
    6: { text: '已关闭', type: 'info' }
  }[status] || { text: '未知', type: 'info' }
}

function genderText(value) {
  return { 0: '不限', 1: '仅男生', 2: '仅女生' }[value] || '不限'
}

function feeText(value) {
  return { 0: '免费', 1: 'AA 均摊', 2: '发起者承担' }[value] || '免费'
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const params = { pageNo: pageNo.value, pageSize: pageSize.value }
    if (statusFilter.value !== 'all') params.status = Number(statusFilter.value)
    const data = await pageDemands(params)
    rows.value = data?.list || []
    total.value = data?.total || 0
  } catch (e) {
    error.value = e.message || '需求队列加载失败'
  } finally {
    loading.value = false
  }
}

function onFilterChange() {
  pageNo.value = 1
  load()
}

function onSizeChange() {
  pageNo.value = 1
  load()
}

function openDetail(row) {
  selected.value = { ...row }
  confirming.value = 0
  drawerVisible.value = true
}

// 运营兜底编辑 / 删除
const editVisible = ref(false)
const savingEdit = ref(false)
const editForm = reactive({
  demandId: '',
  title: '',
  locationName: '',
  startTime: '',
  endTime: '',
  needCount: 2,
  status: 2,
  description: ''
})

function openEdit(row) {
  editForm.demandId = row.demandId
  editForm.title = row.title || ''
  editForm.locationName = row.locationName || ''
  editForm.startTime = row.startTime || ''
  editForm.endTime = row.endTime || ''
  editForm.needCount = row.needCount || 2
  editForm.status = row.status ?? 2
  editForm.description = row.description || ''
  editVisible.value = true
}

async function submitEdit() {
  if (!editForm.title.trim()) {
    ElMessage.warning('标题不能为空')
    return
  }
  savingEdit.value = true
  try {
    await updateDemandByAdmin(editForm.demandId, {
      title: editForm.title.trim(),
      locationName: editForm.locationName,
      startTime: editForm.startTime || null,
      endTime: editForm.endTime || null,
      needCount: editForm.needCount,
      status: editForm.status,
      description: editForm.description
    })
    ElMessage.success('已保存')
    editVisible.value = false
    await load()
  } catch (e) {
    ElMessage.error(e.message || '保存失败')
  } finally {
    savingEdit.value = false
  }
}

async function removeDemand(row) {
  try {
    await ElMessageBox.confirm(
      `确定删除需求「${row.title}」？删除后广场和详情页都看不到，已报名的搭子会受影响。`,
      '删除需求',
      { type: 'warning', confirmButtonText: '删除', confirmButtonClass: 'el-button--danger' }
    )
  } catch (e) {
    return
  }
  try {
    await deleteDemandByAdmin(row.demandId)
    ElMessage.success('已删除')
    await load()
  } catch (e) {
    ElMessage.error(e.message || '删除失败')
  }
}

async function review(action) {
  if (!selected.value) return
  const isPass = action === 1
  reviewing.value = action
  try {
    await reviewDemand({
      demandId: selected.value.demandId,
      action,
      remark: isPass ? '' : auditRemark.value.trim()
    })
    ElMessage.success(isPass ? '已通过，需求进入招募中' : '已驳回，需求已关闭')
    confirming.value = 0
    auditRemark.value = ''
    drawerVisible.value = false
    await load()
  } catch (e) {
    ElMessage.error(e.message || '操作失败')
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
.detail-note {
  margin-top: 16px;
  padding: 12px 14px;
  border-radius: 10px;
  background: #f7f8fa;
}

.detail-note__title {
  margin-bottom: 6px;
  font-size: 13px;
  font-weight: 600;
  color: #4e5969;
}

.detail-note__body {
  font-size: 13px;
  line-height: 1.7;
  color: #1f2329;
  white-space: pre-wrap;
}

.review-confirm {
  margin-top: 16px;
  padding: 12px 14px;
  border: 1px solid #ffd8bf;
  border-radius: 10px;
  background: #fff7f0;
}

.review-confirm__text {
  font-size: 13px;
  line-height: 1.6;
  color: #873800;
}

.review-confirm__actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 12px;
}
</style>
