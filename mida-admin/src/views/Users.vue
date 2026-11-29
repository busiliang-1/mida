<template>
  <div>
    <section class="panel">
      <div class="panel-head">
        <div>
          <div class="panel-title">用户查询与处置</div>
          <div class="panel-desc">
            平台用户列表接口还没开，先用“用户 ID + 认证记录线索”查风险事件；封禁/解封走风控黑名单接口。
          </div>
        </div>
        <el-button :icon="Refresh" :loading="loadingUsers" @click="loadUsers">刷新线索</el-button>
      </div>

      <el-alert
        type="info"
        show-icon
        :closable="false"
        title="后端暂无平台用户分页/状态接口：用户线索取自认证记录，处置只做黑名单增删，解封按用户 ID 操作。"
        style="margin-bottom: 16px"
      />

      <div class="search-row">
        <el-input
          v-model="userId"
          clearable
          placeholder="输入觅搭用户 ID，例如 2126523831485534209"
          style="max-width: 420px"
          @keyup.enter="searchUser"
        >
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-button type="primary" :loading="loadingEvents" @click="searchUser">查风险档案</el-button>
        <el-button :disabled="!userId" @click="openBlacklist">拉黑/封禁</el-button>
        <el-button :disabled="!userId" type="danger" plain @click="unblock">解除封禁</el-button>
      </div>
    </section>

    <div class="grid-two">
      <section class="panel">
        <div class="panel-head">
          <div>
            <div class="panel-title">最近认证用户线索</div>
            <div class="panel-desc">从认证记录里去重，点一行即可查该用户风险事件。</div>
          </div>
          <span class="muted">{{ authUsers.length }} 人</span>
        </div>

        <el-table v-loading="loadingUsers" :data="authUsers" row-key="userId" size="small" @row-click="onRowClick">
          <el-table-column label="用户 ID" min-width="190">
            <template #default="{ row }"><span class="mono">{{ row.userId }}</span></template>
          </el-table-column>
          <el-table-column label="最近认证" width="110">
            <template #default="{ row }">{{ authTypeText(row.authType) }}</template>
          </el-table-column>
          <el-table-column label="等级" width="70" align="center">
            <template #default="{ row }">L{{ row.authLevel }}</template>
          </el-table-column>
          <el-table-column label="最近提交" width="150">
            <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="90">
            <template #default="{ row }">
              <el-button link type="primary" @click.stop="selectUser(row.userId)">查看</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <el-empty description="还没有认证用户线索" :image-size="70" />
          </template>
        </el-table>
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
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh, Search } from '@element-plus/icons-vue'
import { pageAuthRecords, addBlacklist, removeBlacklist, listRiskEvents, scoreRisk } from '@/api/admin'
import { formatDateTime } from '@/utils/format'

const userId = ref('')
const amount = ref(0)
const authUsers = ref([])
const events = ref([])
const error = ref('')
const loadingUsers = ref(false)
const loadingEvents = ref(false)
const scoring = ref(false)
const scoreResult = ref(null)
const blacklistVisible = ref(false)
const blacklisting = ref(false)
const blacklistForm = reactive({ type: 3, reason: '' })

function authTypeText(type) {
  return type === 2 ? '学籍认证' : '实名认证'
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

async function loadUsers() {
  loadingUsers.value = true
  try {
    const data = await pageAuthRecords({ pageNo: 1, pageSize: 50 })
    const seen = new Map()
    for (const row of data.list || []) {
      const key = String(row.userId)
      if (!seen.has(key)) seen.set(key, row)
    }
    authUsers.value = [...seen.values()]
    if (!userId.value && authUsers.value.length) {
      await selectUser(authUsers.value[0].userId)
    }
  } catch (e) {
    ElMessage.error(e?.message || '用户线索加载失败')
  } finally {
    loadingUsers.value = false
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

onMounted(loadUsers)
</script>

<style scoped>
.search-row {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  align-items: center;
}
</style>
