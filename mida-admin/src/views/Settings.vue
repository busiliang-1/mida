<template>
  <section class="panel">
    <div class="panel-head">
      <div>
        <div class="panel-title">运营配置</div>
        <div class="panel-desc">
          套餐、限额、权重写入系统参数表 <span class="mono">infra_config</span>；H5 端读取还没接，先把运营侧维护入口做通。
        </div>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="loadAll">刷新</el-button>
    </div>

    <el-alert
      type="info"
      show-icon
      :closable="false"
      title="规划里的 /api/v1/admin/configs/{key} 后端未实现，本页改用 /admin-api/infra/config 真实落库；改完要 H5 读同一批 key 才生效。"
      style="margin-bottom: 16px"
    />

    <el-alert v-if="error" class="error-box" type="error" show-icon :closable="false" :title="error" />

    <el-tabs v-model="tab">
      <el-tab-pane label="会员套餐" name="plans">
        <el-table :data="planRows" size="small" border>
          <el-table-column prop="name" label="套餐" width="100" />
          <el-table-column label="天数" width="130">
            <template #default="{ row }"><el-input-number v-model="row.days" :min="1" :controls="false" style="width: 100%" /></template>
          </el-table-column>
          <el-table-column label="售价（元）" width="140">
            <template #default="{ row }"><el-input-number v-model="row.price" :min="0" :precision="2" :controls="false" style="width: 100%" /></template>
          </el-table-column>
          <el-table-column label="原价（元）" width="140">
            <template #default="{ row }"><el-input-number v-model="row.originalPrice" :min="0" :precision="2" :controls="false" style="width: 100%" /></template>
          </el-table-column>
          <el-table-column label="角标" min-width="150">
            <template #default="{ row }"><el-input v-model="row.tag" maxlength="20" placeholder="例如 最受欢迎" /></template>
          </el-table-column>
          <el-table-column label="配置键" min-width="220">
            <template #default="{ row }"><span class="mono muted">{{ row.key }}</span></template>
          </el-table-column>
        </el-table>
        <div class="tab-actions">
          <span class="muted">当前 H5 默认：月卡 18 / 季卡 48 / 年卡 168</span>
          <el-button type="primary" :loading="saving === 'plans'" @click="savePlans">保存套餐</el-button>
        </div>
      </el-tab-pane>

      <el-tab-pane label="限额" name="limits">
        <el-form label-position="top" class="config-form">
          <el-form-item label="每日报名上限">
            <el-input-number v-model="limitForm.dailyApply" :min="0" :controls="false" style="width: 100%" />
            <div class="field-hint">单用户每天最多报名几个需求</div>
          </el-form-item>
          <el-form-item label="每日打招呼上限">
            <el-input-number v-model="limitForm.dailyGreet" :min="0" :controls="false" style="width: 100%" />
            <div class="field-hint">单用户每天最多发起几次搭子会话</div>
          </el-form-item>
          <el-form-item label="单笔转账上限（元）">
            <el-input-number v-model="limitForm.transferSingle" :min="0" :precision="2" :controls="false" style="width: 100%" />
            <div class="field-hint">超过后进入大额延迟到账</div>
          </el-form-item>
          <el-form-item label="会员单日转账上限（元）">
            <el-input-number v-model="limitForm.memberTransferDay" :min="0" :precision="2" :controls="false" style="width: 100%" />
            <div class="field-hint">会员权益里的单日额度</div>
          </el-form-item>
        </el-form>
        <div class="tab-actions">
          <span class="muted">这里只存参数，风控代码目前写死 200 元大额阈值</span>
          <el-button type="primary" :loading="saving === 'limits'" @click="saveLimits">保存限额</el-button>
        </div>
      </el-tab-pane>

      <el-tab-pane label="匹配权重" name="weights">
        <el-form label-position="top" class="config-form">
          <el-form-item label="曝光权重">
            <el-input-number v-model="weightForm.exposure" :min="0" :step="0.1" :precision="2" :controls="false" style="width: 100%" />
            <div class="field-hint">会员/优质内容在广场排序里的加成</div>
          </el-form-item>
          <el-form-item label="距离权重">
            <el-input-number v-model="weightForm.distance" :min="0" :step="0.1" :precision="2" :controls="false" style="width: 100%" />
            <div class="field-hint">附近推荐中距离因子的占比</div>
          </el-form-item>
          <el-form-item label="信用权重">
            <el-input-number v-model="weightForm.credit" :min="0" :step="0.1" :precision="2" :controls="false" style="width: 100%" />
            <div class="field-hint">信用分/认证等级对排序的影响</div>
          </el-form-item>
        </el-form>
        <div class="tab-actions">
          <span class="muted">权重算法还没落到后端，先维护配置值</span>
          <el-button type="primary" :loading="saving === 'weights'" @click="saveWeights">保存权重</el-button>
        </div>
      </el-tab-pane>

      <el-tab-pane label="内容风控" name="risk">
        <div class="risk-grid">
          <div class="risk-block">
            <div class="panel-title" style="font-size: 14px">敏感词库</div>
            <div class="panel-desc" style="margin: 6px 0 12px">当前版本 v{{ sensitive.version ?? '—' }}，共 {{ sensitive.words ?? '—' }} 个词。</div>
            <el-form label-position="top">
              <el-form-item label="新增敏感词">
                <el-input v-model="newWord" placeholder="例如：兼职刷单" maxlength="20" show-word-limit />
              </el-form-item>
              <el-button type="primary" plain :loading="addingWord" :disabled="!newWord.trim()" @click="addWord">热加载新增</el-button>
            </el-form>
          </div>

          <div class="risk-block">
            <div class="panel-title" style="font-size: 14px">命中测试</div>
            <div class="panel-desc" style="margin: 6px 0 12px">输入一段内容，看会不会进人工审核队列。</div>
            <el-form label-position="top">
              <el-form-item label="测试文本">
                <el-input v-model="testText" type="textarea" :rows="3" maxlength="300" show-word-limit />
              </el-form-item>
            </el-form>
            <el-button type="primary" plain :loading="checking" :disabled="!testText.trim()" @click="checkText">开始检测</el-button>

            <el-alert
              v-if="testResult"
              :type="testResult.verdict === 'HIT' ? 'warning' : 'success'"
              :title="testResult.verdict === 'HIT' ? `命中 ${testResult.hits.length} 个敏感词` : '未命中敏感词'"
              show-icon
              :closable="false"
              style="margin-top: 14px"
            >
              <div v-if="testResult.hits?.length" class="hit-words">
                <el-tag v-for="hit in testResult.hits" :key="hit" type="danger" effect="plain">{{ hit }}</el-tag>
              </div>
            </el-alert>
          </div>
        </div>
      </el-tab-pane>
    </el-tabs>
  </section>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import {
  addSensitiveWord,
  checkSensitiveText,
  createConfig,
  getSensitiveDictVersion,
  pageConfigs,
  updateConfig
} from '@/api/admin'

const tab = ref('plans')
const loading = ref(false)
const saving = ref('')
const error = ref('')
const configIndex = reactive({})

const planRows = reactive([
  { key: 'mate.member.plan.monthly', name: '月卡', days: 30, price: 18, originalPrice: 25, tag: '' },
  { key: 'mate.member.plan.quarterly', name: '季卡', days: 90, price: 48, originalPrice: 75, tag: '最受欢迎' },
  { key: 'mate.member.plan.annual', name: '年卡', days: 365, price: 168, originalPrice: 300, tag: '省 132 元' }
])

const limitForm = reactive({
  dailyApply: 5,
  dailyGreet: 20,
  transferSingle: 2000,
  memberTransferDay: 20000
})

const weightForm = reactive({
  exposure: 1.2,
  distance: 0.3,
  credit: 0.2
})

const limitKeys = {
  dailyApply: { key: 'mate.limit.daily_apply', name: '每日报名上限' },
  dailyGreet: { key: 'mate.limit.daily_greet', name: '每日打招呼上限' },
  transferSingle: { key: 'mate.limit.transfer_single', name: '单笔转账上限' },
  memberTransferDay: { key: 'mate.limit.member_transfer_day', name: '会员单日转账上限' }
}

const weightKeys = {
  exposure: { key: 'mate.weight.exposure', name: '曝光权重' },
  distance: { key: 'mate.weight.distance', name: '距离权重' },
  credit: { key: 'mate.weight.credit', name: '信用权重' }
}

const sensitive = reactive({ version: null, words: null })
const testText = ref('周末邛海骑行，先转账 200 保证金留位置')
const testResult = ref(null)
const newWord = ref('')
const checking = ref(false)
const addingWord = ref(false)

function safeJson(value) {
  try {
    return JSON.parse(value)
  } catch {
    return null
  }
}

async function loadAll() {
  loading.value = true
  error.value = ''
  try {
    await Promise.all([loadConfigs(), loadSensitive()])
  } catch (e) {
    error.value = e?.message || '配置加载失败'
  } finally {
    loading.value = false
  }
}

async function loadConfigs() {
  const data = await pageConfigs({ pageNo: 1, pageSize: 100 })
  const list = (data.list || []).filter((row) => String(row.key || '').startsWith('mate.'))
  for (const key of Object.keys(configIndex)) delete configIndex[key]
  list.forEach((row) => {
    configIndex[row.key] = row
  })

  planRows.forEach((row) => {
    const config = configIndex[row.key]
    if (!config) return
    const parsed = safeJson(config.value)
    if (!parsed) return
    row.name = parsed.name ?? row.name
    row.days = Number(parsed.days ?? row.days)
    row.price = Number(parsed.price ?? row.price)
    row.originalPrice = Number(parsed.originalPrice ?? row.originalPrice)
    row.tag = parsed.tag ?? row.tag
  })

  limitForm.dailyApply = readNumber(limitKeys.dailyApply.key, limitForm.dailyApply)
  limitForm.dailyGreet = readNumber(limitKeys.dailyGreet.key, limitForm.dailyGreet)
  limitForm.transferSingle = readNumber(limitKeys.transferSingle.key, limitForm.transferSingle)
  limitForm.memberTransferDay = readNumber(limitKeys.memberTransferDay.key, limitForm.memberTransferDay)

  weightForm.exposure = readNumber(weightKeys.exposure.key, weightForm.exposure)
  weightForm.distance = readNumber(weightKeys.distance.key, weightForm.distance)
  weightForm.credit = readNumber(weightKeys.credit.key, weightForm.credit)
}

function readNumber(key, fallback) {
  const config = configIndex[key]
  if (!config) return fallback
  const value = Number(config.value)
  return Number.isFinite(value) ? value : fallback
}

async function saveConfig(key, name, value) {
  const body = {
    category: 'mate',
    name,
    key,
    value: String(value),
    visible: true,
    remark: '觅搭 A1 运营配置'
  }
  const existing = configIndex[key]
  if (existing?.id) {
    await updateConfig({ ...body, id: existing.id })
    configIndex[key] = { ...existing, ...body }
  } else {
    const id = await createConfig(body)
    configIndex[key] = { ...body, id }
  }
}

async function savePlans() {
  saving.value = 'plans'
  try {
    for (const row of planRows) {
      const value = JSON.stringify({
        name: row.name,
        days: row.days,
        price: row.price,
        originalPrice: row.originalPrice,
        tag: row.tag
      })
      await saveConfig(row.key, `${row.name}套餐`, value)
    }
    ElMessage.success('套餐已保存')
  } catch (e) {
    ElMessage.error(e?.message || '套餐保存失败')
  } finally {
    saving.value = ''
  }
}

async function saveLimits() {
  saving.value = 'limits'
  try {
    for (const [field, meta] of Object.entries(limitKeys)) {
      await saveConfig(meta.key, meta.name, limitForm[field])
    }
    ElMessage.success('限额已保存')
  } catch (e) {
    ElMessage.error(e?.message || '限额保存失败')
  } finally {
    saving.value = ''
  }
}

async function saveWeights() {
  saving.value = 'weights'
  try {
    for (const [field, meta] of Object.entries(weightKeys)) {
      await saveConfig(meta.key, meta.name, weightForm[field])
    }
    ElMessage.success('权重已保存')
  } catch (e) {
    ElMessage.error(e?.message || '权重保存失败')
  } finally {
    saving.value = ''
  }
}

async function loadSensitive() {
  const data = await getSensitiveDictVersion()
  sensitive.version = data?.version ?? null
  sensitive.words = data?.words ?? null
}

async function checkText() {
  if (!testText.value.trim() || checking.value) return
  checking.value = true
  try {
    testResult.value = await checkSensitiveText(testText.value)
  } catch (e) {
    testResult.value = null
    ElMessage.error(e?.message || '敏感词检测失败')
  } finally {
    checking.value = false
  }
}

async function addWord() {
  if (!newWord.value.trim() || addingWord.value) return
  addingWord.value = true
  try {
    await addSensitiveWord(newWord.value.trim())
    ElMessage.success('敏感词已热加载')
    newWord.value = ''
    await loadSensitive()
  } catch (e) {
    ElMessage.error(e?.message || '敏感词新增失败')
  } finally {
    addingWord.value = false
  }
}

onMounted(loadAll)
</script>

<style scoped>
.config-form {
  display: grid;
  max-width: 760px;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 22px;
}

.field-hint {
  margin-top: 5px;
  color: var(--muted);
  font-size: 11px;
}

.tab-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  margin-top: 16px;
}

.risk-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.risk-block {
  padding: 16px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: #fff;
}

.hit-words {
  display: flex;
  gap: 6px;
  margin-top: 8px;
  flex-wrap: wrap;
}

@media (max-width: 900px) {
  .config-form,
  .risk-grid {
    grid-template-columns: 1fr;
  }
}
</style>
