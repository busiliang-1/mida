<template>
  <div>
    <section class="panel">
      <div class="panel-head">
        <div>
          <div class="panel-title">用户查询与处置</div>
          <div class="panel-desc">
            平台用户按注册时间倒序游标分页；点一行即可查风险事件，封禁/解封走风控黑名单接口。
          </div>
        </div>
        <el-button :icon="Refresh" :loading="loadingUsers" @click="reloadUsers">刷新</el-button>
      </div>

      <div class="search-row">
        <el-input
          v-model="keyword"
          clearable
          placeholder="按昵称搜索"
          style="max-width: 220px"
          @keyup.enter="reloadUsers"
          @clear="reloadUsers"
        >
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="statusFilter" placeholder="全部状态" style="width: 150px" @change="reloadUsers">
          <el-option label="全部状态" :value="null" />
          <el-option label="正常" :value="0" />
          <el-option label="限制" :value="1" />
          <el-option label="封禁" :value="2" />
        </el-select>
        <el-input
          v-model="userId"
          clearable
          placeholder="或直接输入用户 ID"
          style="max-width: 300px"
          @keyup.enter="searchUser"
        />
        <el-button type="primary" :loading="loadingEvents" @click="searchUser">查风险档案</el-button>
        <el-button :disabled="!userId" @click="openBlacklist">拉黑/封禁</el-button>
        <el-button :disabled="!userId" type="danger" plain @click="unblock">解除封禁</el-button>
      </div>
    </section>

    <div class="grid-two">
      <section class="panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">平台用户</div>
            <div class="panel-desc">已加载 {{ users.length }} 人<span v-if="hasMore">，还有更多</span>。</div>
          </div>
        </div>

        <el-table v-loading="loadingUsers" :data="users" row-key="userId" size="small" @row-click="onRowClick">
          <el-table-column label="用户 ID" min-width="180">
            <template #default="{ row }"><span class="mono">{{ row.userId }}</span></template>
          </el-table-column>
          <el-table-column label="昵称" min-width="120">
            <template #default="{ row }">{{ row.nickname || '—' }}</template>
          </el-table-column>
          <el-table-column label="等级" width="70" align="center">
            <template #default="{ row }">L{{ row.authLevel ?? 1 }}</template>
          </el-table-column>
          <el-table-column label="信用分" width="80" align="center">
            <template #default="{ row }">{{ row.creditScore ?? 0 }}</template>
          </el-table-column>
          <el-table-column label="密码" width="90" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.hasPassword" size="small" type="success" effect="plain">已设</el-tag>
              <el-tag v-else size="small" type="info" effect="plain">未设</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="80" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="statusTag(row.status).type" effect="plain">{{ statusTag(row.status).text }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="注册时间" width="150">
            <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="180">
            <template #default="{ row }">
              <el-button link type="primary" @click.stop="selectUser(row.userId)">查看</el-button>
              <el-button link type="primary" @click.stop="openEdit(row)">编辑</el-button>
              <el-button link type="danger" @click.stop="removeUser(row)">删除</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <el-empty description="没有匹配的用户" :image-size="70" />
          </template>
        </el-table>

        <div v-if="hasMore" class="load-more">
          <el-button :loading="loadingMore" @click="loadMore">加载更多</el-button>
        </div>
      </section>

      <section class="panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">风险评分试算</div>
            <div class="panel-desc">命中黑名单→冻结；金额超过 200→延迟到账；其余放行。试算会写一条风险事件。</div>
          </div>
        </div>

        <el-form label-position="top">
          <el-form-item label="用户 ID">
            <el-input :model-value="userId" disabled placeholder="先选用户" />
          </el-form-item>
          <el-form-item label="转账金额（元）">
            <el-input-number v-model="amount" :min="0" :precision="2" style="width: 100%" />
          </el-form-item>
          <el-button type="primary" plain :loading="scoring" :disabled="!userId" @click="runScore">试算风险</el-button>
        </el-form>

        <el-alert
          v-if="scoreResult"
          :type="scoreResult.riskLevel === 2 ? 'error' : scoreResult.riskLevel === 1 ? 'warning' : 'success'"
          :title="`风险等级 ${scoreResult.riskLevel} · ${adviceText(scoreResult.advice)}`"
          show-icon
          :closable="false"
          style="margin-top: 16px"
        />
      </section>
    </div>

    <section class="panel">
      <div class="panel-head">
        <div>
          <div class="panel-title">风险事件</div>
          <div class="panel-desc">
            当前用户 <span class="mono">{{ userId || '未选择' }}</span>，共 {{ events.length }} 条。
          </div>
        </div>
        <el-button :icon="Refresh" :loading="loadingEvents" :disabled="!userId" @click="loadEvents">刷新事件</el-button>
      </div>

      <el-alert v-if="error" class="error-box" type="error" show-icon :closable="false" :title="error" />
      <el-empty v-if="!loadingEvents && !events.length" description="该用户暂无风险事件" :image-size="80" />
      <el-table v-else v-loading="loadingEvents" :data="events" row-key="eventId" stripe size="small">
        <el-table-column label="事件 ID" min-width="190">
          <template #default="{ row }"><span class="mono">{{ row.eventId }}</span></template>
        </el-table-column>
        <el-table-column label="事件类型" width="110">
          <template #default="{ row }">{{ row.eventType }}</template>
        </el-table-column>
        <el-table-column label="命中规则" width="100" align="center">
          <template #default="{ row }">#{{ row.ruleId }}</template>
        </el-table-column>
        <el-table-column label="评分" width="80" align="center">
          <template #default="{ row }">{{ row.score }}</template>
        </el-table-column>
        <el-table-column label="建议" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="adviceTag(row.advice).type" effect="plain">{{ adviceTag(row.advice).text }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
        </el-table-column>
        <template #empty>
          <el-empty description="该用户暂无风险事件" :image-size="70" />
        </template>
      </el-table>
    </section>

    <teleport to="body">
      <div v-if="blacklistVisible" class="modal-mask" @click.self="blacklistVisible = false">
        <div class="modal-card">
          <header class="modal-head">
            <div>
              <div class="panel-title">拉黑 / 封禁用户</div>
              <div class="panel-desc">封禁后该用户登录和交易都会被风控拦截</div>
            </div>
            <button class="side-close" type="button" @click="blacklistVisible = false">×</button>
          </header>

          <div class="modal-body">
            <el-form label-position="top">
              <el-form-item label="用户 ID">
                <el-input :model-value="userId" disabled />
              </el-form-item>
              <el-form-item label="处置类型">
                <el-select v-model="blacklistForm.type" style="width: 100%">
                  <el-option label="账号封禁（默认）" :value="3" />
                  <el-option label="限制发言" :value="1" />
                  <el-option label="限制交易" :value="2" />
                </el-select>
              </el-form-item>
              <el-form-item label="原因">
                <el-input v-model="blacklistForm.reason" type="textarea" :rows="3" maxlength="100" show-word-limit placeholder="例如：举报查实，骚扰多名用户" />
              </el-form-item>
            </el-form>
          </div>

          <footer class="modal-foot">
            <el-button @click="blacklistVisible = false">取消</el-button>
            <el-button type="danger" :loading="blacklisting" @click="submitBlacklist">确认拉黑</el-button>
          </footer>
        </div>
      </div>
    </teleport>

    <teleport to="body">
      <div v-if="editVisible" class="modal-mask" @click.self="editVisible = false">
        <div class="modal-card">
          <header class="modal-head">
            <div>
              <div class="panel-title">编辑用户</div>
              <div class="panel-desc">只改昵称、等级、信用分和状态；手机号和密码不在这里动</div>
            </div>
            <button class="side-close" type="button" @click="editVisible = false">×</button>
          </header>

          <div class="modal-body">
            <el-form label-position="top">
              <el-form-item label="用户 ID">
                <el-input :model-value="editForm.userId" disabled />
              </el-form-item>
              <el-form-item label="昵称">
                <el-input v-model="editForm.nickname" maxlength="32" show-word-limit />
              </el-form-item>
              <el-form-item label="认证等级">
                <el-select v-model="editForm.authLevel" style="width: 100%">
                  <el-option label="L1 未认证" :value="1" />
                  <el-option label="L2 实名" :value="2" />
                  <el-option label="L3 学生" :value="3" />
                  <el-option label="L4 校园大使" :value="4" />
                </el-select>
              </el-form-item>
              <el-form-item label="信用分">
                <el-input-number v-model="editForm.creditScore" :min="0" :max="1000" style="width: 100%" />
              </el-form-item>
              <el-form-item label="状态">
                <el-select v-model="editForm.status" style="width: 100%">
                  <el-option label="正常" :value="0" />
                  <el-option label="限制" :value="1" />
                  <el-option label="封禁" :value="2" />
                </el-select>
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
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh, Search } from '@element-plus/icons-vue'
import { pageUsers, addBlacklist, removeBlacklist, listRiskEvents, scoreRisk, updateUserByAdmin, deleteUserByAdmin } from '@/api/admin'
import { formatDateTime } from '@/utils/format'

const userId = ref('')
const keyword = ref('')
const statusFilter = ref(null)
const amount = ref(0)
const users = ref([])
const nextCursor = ref('')
const hasMore = ref(false)
const events = ref([])
const error = ref('')
const loadingUsers = ref(false)
const loadingMore = ref(false)
const loadingEvents = ref(false)
const scoring = ref(false)
const scoreResult = ref(null)
const blacklistVisible = ref(false)
const blacklisting = ref(false)
const blacklistForm = reactive({ type: 3, reason: '' })

// 编辑用户
const editVisible = ref(false)
const savingEdit = ref(false)
const editForm = reactive({ userId: '', nickname: '', authLevel: 1, creditScore: 0, status: 0 })

function openEdit(row) {
  editForm.userId = row.userId
  editForm.nickname = row.nickname || ''
  editForm.authLevel = row.authLevel ?? 1
  editForm.creditScore = row.creditScore ?? 0
  editForm.status = row.status ?? 0
  editVisible.value = true
}

async function submitEdit() {
  if (!editForm.nickname.trim()) {
    ElMessage.warning('昵称不能为空')
    return
  }
  savingEdit.value = true
  try {
    await updateUserByAdmin(editForm.userId, {
      nickname: editForm.nickname.trim(),
      authLevel: editForm.authLevel,
      creditScore: editForm.creditScore,
      status: editForm.status
    })
    ElMessage.success('已保存')
    editVisible.value = false
    await reloadUsers()
  } catch (e) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    savingEdit.value = false
  }
}

async function removeUser(row) {
  try {
    await ElMessageBox.confirm(
      `确定删除用户「${row.nickname || row.userId}」？删除后该账号无法再登录，历史内容保留。`,
      '删除用户',
      { type: 'warning', confirmButtonText: '删除', confirmButtonClass: 'el-button--danger' }
    )
  } catch (e) {
    return
  }
  try {
    await deleteUserByAdmin(row.userId)
    ElMessage.success('已删除')
    await reloadUsers()
  } catch (e) {
    ElMessage.error(e?.message || '删除失败')
  }
}

function statusTag(status) {
  return {
    0: { text: '正常', type: 'success' },
    1: { text: '限制', type: 'warning' },
    2: { text: '封禁', type: 'danger' }
  }[status] || { text: `状态 ${status ?? '—'}`, type: 'info' }
}

function adviceText(advice) {
  return { 0: '放行', 1: '延迟到账', 2: '冻结 / 拦截' }[advice] || `建议 #${advice}`
}

function adviceTag(advice) {
  return {
    0: { text: '放行', type: 'success' },
    1: { text: '延迟', type: 'warning' },
    2: { text: '冻结', type: 'danger' }
  }[advice] || { text: '未知', type: 'info' }
}

async function fetchUsers(reset = false) {
  if (reset) {
    nextCursor.value = ''
    users.value = []
  }
  const data = await pageUsers({
    size: 20,
    cursor: nextCursor.value || undefined,
    keyword: keyword.value.trim() || undefined,
    status: statusFilter.value === null ? undefined : statusFilter.value
  })
  const list = data.list || []
  users.value = reset ? list : [...users.value, ...list]
  nextCursor.value = data.nextCursor || ''
  hasMore.value = Boolean(data.hasMore)
}

async function reloadUsers() {
  loadingUsers.value = true
  try {
    await fetchUsers(true)
    if (!userId.value && users.value.length) await selectUser(users.value[0].userId)
  } catch (e) {
    ElMessage.error(e?.message || '用户列表加载失败')
  } finally {
    loadingUsers.value = false
  }
}

async function loadMore() {
  if (!hasMore.value || loadingMore.value) return
  loadingMore.value = true
  try {
    await fetchUsers(false)
  } catch (e) {
    ElMessage.error(e?.message || '加载更多失败')
  } finally {
    loadingMore.value = false
  }
}

async function loadEvents() {
  if (!userId.value) return
  loadingEvents.value = true
  error.value = ''
  try {
    events.value = await listRiskEvents(userId.value)
  } catch (e) {
    events.value = []
    error.value = e?.message || '风险事件加载失败'
  } finally {
    loadingEvents.value = false
  }
}

async function selectUser(id) {
  userId.value = String(id)
  scoreResult.value = null
  await loadEvents()
}

async function searchUser() {
  const trimmed = userId.value.trim()
  if (!trimmed) {
    ElMessage.warning('先输入用户 ID')
    return
  }
  userId.value = trimmed
  await loadEvents()
}

function onRowClick(row) {
  selectUser(row.userId)
}

function openBlacklist() {
  if (!userId.value) return
  blacklistForm.type = 3
  blacklistForm.reason = ''
  blacklistVisible.value = true
}

async function submitBlacklist() {
  if (blacklisting.value) return
  if (!blacklistForm.reason.trim()) {
    ElMessage.warning('请写拉黑原因')
    return
  }
  blacklisting.value = true
  try {
    await addBlacklist({
      userId: userId.value,
      type: blacklistForm.type,
      reason: blacklistForm.reason.trim()
    })
    ElMessage.success('已提交拉黑')
    blacklistVisible.value = false
    await loadEvents()
  } catch (e) {
    ElMessage.error(e?.message || '拉黑失败')
  } finally {
    blacklisting.value = false
  }
}

async function unblock() {
  if (!userId.value) return
  const ok = await ElMessageBox.confirm(
    `确认解除用户 ${userId.value} 的黑名单？`,
    '解除封禁',
    { type: 'warning' }
  ).then(() => true).catch(() => false)
  if (!ok) return

  try {
    await removeBlacklist(userId.value)
    ElMessage.success('已解除封禁')
    await loadEvents()
  } catch (e) {
    ElMessage.error(e?.message || '解除失败')
  }
}

async function runScore() {
  if (!userId.value || scoring.value) return
  scoring.value = true
  try {
    scoreResult.value = await scoreRisk({
      userId: userId.value,
      scene: 1,
      amount: Number(amount.value || 0)
    })
    ElMessage.success('试算完成')
    await loadEvents()
  } catch (e) {
    scoreResult.value = null
    ElMessage.error(e?.message || '风险试算失败')
  } finally {
    scoring.value = false
  }
}

onMounted(reloadUsers)
</script>

<style scoped>
.search-row {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  align-items: center;
}

.load-more {
  margin-top: 12px;
  text-align: center;
}
</style>
