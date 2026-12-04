<template>
  <div class="page--no-tab">
    <van-nav-bar
      title="壳能力自检"
      left-arrow
      fixed
      placeholder
      @click-left="$router.back()"
    />

    <van-cell-group inset title="运行环境">
      <van-cell title="运行容器" :value="isNative ? 'Android 壳（Capacitor）' : 'H5 / 浏览器'" />
      <van-cell title="登录态" :value="token ? '已登录' : '未登录'" />
      <van-cell title="认证等级" :value="`L${authLevel}`" />
    </van-cell-group>

    <van-cell-group inset title="接口地址">
      <van-field
        v-model="apiBase"
        label="API Base"
        placeholder="http://192.168.1.100:48080/api/v1"
        clearable
      />
      <div class="api-tip">
        <span>默认值：{{ defaultBase }}（改完保存即生效，无需重新打包）</span>
        <div class="api-actions">
          <van-button size="mini" type="primary" @click="onSaveBase">保存</van-button>
          <van-button size="mini" plain @click="onResetBase">恢复默认</van-button>
        </div>
      </div>
    </van-cell-group>

    <van-cell-group inset title="接口连通（保存地址后点一次）">
      <div class="check-btns">
        <van-button size="small" type="primary" plain block :loading="pinging" @click="onPing">
          拉取本人资料
        </van-button>
      </div>
    </van-cell-group>

    <van-cell-group inset title="四项桥接">
      <div class="check-btns">
        <van-button size="small" plain block :loading="busy.location" @click="onLocation">
          定位 location.get
        </van-button>
        <van-button size="small" plain block :loading="busy.camera" @click="onCamera">
          相机 camera.capture
        </van-button>
        <van-button size="small" plain block :loading="busy.push" @click="onPush">
          推送 push.request
        </van-button>
        <van-field v-model="orderNo" label="订单号" placeholder="收银台跳转用，可留空" clearable />
        <van-button size="small" plain block :loading="busy.pay" @click="onPay">
          支付 pay.open
        </van-button>
      </div>
    </van-cell-group>

    <div class="result-title mida-section-title">调用结果</div>
    <div class="result-list">
      <van-empty v-if="results.length === 0" description="还没有调用记录" />
      <div v-for="(r, i) in results" :key="i" class="result-item mida-card">
        <div class="result-item__head">
          <span class="result-item__name">{{ r.name }}</span>
          <van-tag :type="r.code === 0 ? 'success' : 'danger'" plain>
            {{ r.code === 0 ? 'OK' : 'FAIL ' + r.code }}
          </van-tag>
          <span class="result-item__time">{{ r.at }}</span>
        </div>
        <div class="result-item__text">{{ r.text }}</div>
        <van-image v-if="r.image" :src="r.image" fit="cover" class="result-item__img" />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive } from 'vue'
import { showToast, showSuccessToast } from 'vant'
import { Bridge } from '@/bridge'
import { getApiBase, getDefaultApiBase, setApiBase } from '@/api/base'
import { getToken } from '@/api/request'
import { getMyProfile } from '@/api/modules/user'
import { useUserStore } from '@/stores/user'
import { ApiError, messageOf } from '@/utils/error'

interface CheckResult {
  name: string
  code: number
  text: string
  at: string
  image?: string
}

const userStore = useUserStore()
const isNative = !!window.Capacitor?.isNativePlatform?.()
const token = getToken()
const authLevel = userStore.authLevel()
const defaultBase = getDefaultApiBase()
const apiBase = ref(getApiBase())
const orderNo = ref('')

const pinging = ref(false)
const busy = reactive({ location: false, camera: false, push: false, pay: false })
const results = ref<CheckResult[]>([])

function push(name: string, code: number, text: string, image?: string) {
  results.value.unshift({
    name,
    code,
    text,
    image,
    at: new Date().toLocaleTimeString(),
  })
}

function onSaveBase() {
  setApiBase(apiBase.value)
  apiBase.value = getApiBase()
  showSuccessToast('已保存，之后的请求走新地址')
}

function onResetBase() {
  setApiBase('')
  apiBase.value = getApiBase()
  showSuccessToast('已恢复默认地址')
}

async function onPing() {
  pinging.value = true
  try {
    const profile = await getMyProfile()
    if (!userStore.profile) await userStore.ensureProfile()
    push('拉取本人资料', 0, `${profile.nickname}｜L${profile.authLevel}｜${profile.userId}`)
  } catch (e) {
    const err = e as ApiError
    push('拉取本人资料', err.code ?? 5001, messageOf(err.code, err.message))
  } finally {
    pinging.value = false
  }
}

async function onLocation() {
  busy.location = true
  const start = Date.now()
  try {
    const res = await Bridge.getLocation()
    const d = res.data
    push(
      '定位',
      res.code,
      res.code === 0
        ? `lng=${d?.lng?.toFixed(6)} lat=${d?.lat?.toFixed(6)} ${d?.coordType}｜${Date.now() - start}ms`
        : res.message || '定位失败',
    )
  } finally {
    busy.location = false
  }
}

async function onCamera() {
  busy.camera = true
  try {
    const res = await Bridge.captureImage()
    const dataUrl = res.data?.dataUrl
    push(
      '相机',
      res.code,
      res.code === 0 ? `已获取图片 ${Math.round((dataUrl?.length ?? 0) / 1024)}KB` : res.message || '拍照失败',
      dataUrl,
    )
  } finally {
    busy.camera = false
  }
}

async function onPush() {
  busy.push = true
  try {
    const res = await Bridge.requestPush()
    push('推送', res.code, res.code === 0 ? `授权：${res.data?.granted ? '已允许' : '被拒绝'}` : res.message || '推送失败')
  } finally {
    busy.push = false
  }
}

async function onPay() {
  if (!orderNo.value.trim()) return showToast('先填一个订单号')
  busy.pay = true
  try {
    const res = await Bridge.openCashier(orderNo.value.trim())
    push('支付', res.code, res.code === 0 ? '已打开收银台' : res.message || '打开失败')
  } finally {
    busy.pay = false
  }
}
</script>

<style scoped>
.api-tip {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 16px;
  font-size: 12px;
  color: var(--mida-text-secondary);
}
.api-tip > span {
  flex: 1;
  min-width: 0;
}
.api-actions {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}
.check-btns {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 12px;
}
.result-list {
  padding: 0 12px 24px;
}
.result-item {
  padding: 12px;
  margin-bottom: 10px;
}
.result-item__head {
  display: flex;
  align-items: center;
  gap: 8px;
}
.result-item__name {
  font-weight: 600;
  font-size: 14px;
}
.result-item__time {
  margin-left: auto;
  font-size: 12px;
  color: var(--mida-text-secondary);
}
.result-item__text {
  margin-top: 6px;
  font-size: 13px;
  color: var(--mida-text-secondary);
  word-break: break-all;
}
.result-item__img {
  width: 100%;
  max-height: 240px;
  margin-top: 8px;
  border-radius: 8px;
}
</style>
