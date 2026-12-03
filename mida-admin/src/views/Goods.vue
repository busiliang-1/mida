<template>
  <section class="panel">
    <div class="panel-head">
      <div>
        <div class="panel-title">二手集市管理</div>
        <div class="panel-desc">后台兜底：改标题价格、强制下架。用户端还有「管理我的闲置」，这里是运营视角。</div>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="reload">刷新</el-button>
    </div>

    <div class="search-row">
      <el-input
        v-model="keyword"
        clearable
        placeholder="按标题搜索"
        style="max-width: 240px"
        @keyup.enter="reload"
        @clear="reload"
      >
        <template #prefix><el-icon><Search /></el-icon></template>
      </el-input>
      <el-select v-model="statusFilter" placeholder="全部状态" style="width: 150px" @change="reload">
        <el-option label="全部状态" :value="null" />
        <el-option label="在售" :value="0" />
        <el-option label="已锁定" :value="1" />
        <el-option label="已完成" :value="2" />
        <el-option label="已下架" :value="3" />
      </el-select>
      <span class="muted">已加载 {{ rows.length }} 件</span>
    </div>

    <el-alert v-if="error" class="error-box" type="error" show-icon :closable="false" :title="error" />

    <el-table v-loading="loading" :data="rows" row-key="goodsId" stripe>
      <el-table-column label="商品 ID" min-width="180">
        <template #default="{ row }"><span class="mono">{{ row.goodsId }}</span></template>
      </el-table-column>
      <el-table-column label="图片" width="80">
        <template #default="{ row }">
          <el-image v-if="row.imageUrl" :src="row.imageUrl" fit="cover" style="width: 44px; height: 44px; border-radius: 8px" />
          <span v-else class="muted">—</span>
        </template>
      </el-table-column>
      <el-table-column label="标题" min-width="200" show-overflow-tooltip>
        <template #default="{ row }">{{ row.title }}</template>
      </el-table-column>
      <el-table-column label="价格" width="100">
        <template #default="{ row }">¥{{ row.price }}</template>
      </el-table-column>
      <el-table-column label="分类" width="90">
        <template #default="{ row }">{{ row.category || '—' }}</template>
      </el-table-column>
      <el-table-column label="卖家" min-width="180">
        <template #default="{ row }">
          <div class="nick">{{ row.sellerNickname || '未知用户' }}</div>
          <div class="mono muted">{{ row.sellerId }}</div>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="statusTag(row.status).type" effect="plain">{{ statusTag(row.status).text }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="发布时间" width="160">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" @click="removeGoods(row)">删除</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="没有匹配的商品" :image-size="80" />
      </template>
    </el-table>

    <div v-if="hasMore" class="load-more">
      <el-button :loading="loadingMore" @click="loadMore">加载更多</el-button>
    </div>
  </section>

  <teleport to="body">
    <div v-if="editVisible" class="modal-mask" @click.self="editVisible = false">
      <div class="modal-card">
        <header class="modal-head">
          <div>
            <div class="panel-title">编辑商品</div>
            <div class="panel-desc">状态改成「已下架」就等于摘下来，用户端不再展示</div>
          </div>
          <button class="side-close" type="button" @click="editVisible = false">×</button>
        </header>

        <div class="modal-body">
          <el-form label-position="top">
            <el-form-item label="商品 ID">
              <el-input :model-value="editForm.goodsId" disabled />
            </el-form-item>
            <el-form-item label="标题">
              <el-input v-model="editForm.title" maxlength="60" show-word-limit />
            </el-form-item>
            <el-form-item label="价格（元）">
              <el-input-number v-model="editForm.price" :min="0" :precision="2" style="width: 100%" />
            </el-form-item>
            <el-form-item label="状态">
              <el-select v-model="editForm.status" style="width: 100%">
                <el-option label="在售" :value="0" />
                <el-option label="已锁定" :value="1" />
                <el-option label="已完成" :value="2" />
                <el-option label="已下架" :value="3" />
              </el-select>
            </el-form-item>
            <el-form-item label="描述">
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
import { Refresh, Search } from '@element-plus/icons-vue'
import { deleteGoodsByAdmin, pageGoodsByAdmin, updateGoodsByAdmin } from '@/api/admin'
import { formatDateTime } from '@/utils/format'

const loading = ref(false)
const loadingMore = ref(false)
const error = ref('')
const rows = ref([])
const keyword = ref('')
const statusFilter = ref(null)
const cursor = ref('')
const hasMore = ref(false)

const editVisible = ref(false)
const savingEdit = ref(false)
const editForm = reactive({ goodsId: '', title: '', price: 0, status: 0, description: '' })

function statusTag(status) {
  return {
    0: { text: '在售', type: 'success' },
    1: { text: '已锁定', type: 'warning' },
    2: { text: '已完成', type: 'info' },
    3: { text: '已下架', type: 'danger' }
  }[status] || { text: '未知', type: 'info' }
}

async function fetchPage(reset = false) {
  const data = await pageGoodsByAdmin({
    size: 20,
    cursor: reset ? undefined : cursor.value || undefined,
    keyword: keyword.value.trim() || undefined,
    status: statusFilter.value === null ? undefined : statusFilter.value
  })
  const list = data?.list || []
  rows.value = reset ? list : [...rows.value, ...list]
  cursor.value = data?.nextCursor || ''
  hasMore.value = Boolean(data?.hasMore)
}

async function reload() {
  loading.value = true
  error.value = ''
  try {
    await fetchPage(true)
  } catch (e) {
    rows.value = []
    error.value = e?.message || '商品列表加载失败'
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

function openEdit(row) {
  editForm.goodsId = row.goodsId
  editForm.title = row.title || ''
  editForm.price = Number(row.price || 0)
  editForm.status = row.status ?? 0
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
    await updateGoodsByAdmin(editForm.goodsId, {
      title: editForm.title.trim(),
      price: editForm.price,
      status: editForm.status,
      description: editForm.description
    })
    ElMessage.success('已保存')
    editVisible.value = false
    await reload()
  } catch (e) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    savingEdit.value = false
  }
}

async function removeGoods(row) {
  try {
    await ElMessageBox.confirm(`确定删除商品「${row.title}」？删除后用户端立即不可见。`, '删除商品', {
      type: 'warning',
      confirmButtonText: '删除',
      confirmButtonClass: 'el-button--danger'
    })
  } catch (e) {
    return
  }
  try {
    await deleteGoodsByAdmin(row.goodsId)
    ElMessage.success('已删除')
    await reload()
  } catch (e) {
    ElMessage.error(e?.message || '删除失败')
  }
}

onMounted(reload)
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
}
</style>
