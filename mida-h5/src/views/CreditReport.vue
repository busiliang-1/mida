<template>
  <div class="page credit">
    <van-nav-bar title="信用分" left-arrow fixed placeholder @click-left="router.back()" />

    <!-- 顶部：分数字环 + 等级，参考芝麻信用那张"分数即身份"的头图 -->
    <div class="credit-hero">
      <span class="credit-hero__orb credit-hero__orb--one" />
      <span class="credit-hero__orb credit-hero__orb--two" />

      <div class="credit-hero__ring">
        <svg viewBox="0 0 200 200" class="credit-hero__svg">
          <defs>
            <linearGradient id="creditRing" x1="0" y1="0" x2="1" y2="1">
              <stop offset="0%" stop-color="#fff7f0" />
              <stop offset="100%" stop-color="#ffe2cf" />
            </linearGradient>
          </defs>
          <circle cx="100" cy="100" r="86" fill="none" stroke="rgba(255, 255, 255, 0.28)" stroke-width="11" />
          <circle
            cx="100"
            cy="100"
            r="86"
            fill="none"
            stroke="url(#creditRing)"
            stroke-width="11"
            stroke-linecap="round"
            :stroke-dasharray="ringDash"
            transform="rotate(-90 100 100)"
          />
        </svg>
        <div class="credit-hero__score">
          <strong>{{ loaded ? score : '—' }}</strong>
          <span>信用分</span>
        </div>
      </div>

      <div class="credit-hero__level">{{ detail.level || (loaded ? '' : '评估中') }}</div>
      <div class="credit-hero__desc">{{ detail.levelDesc || '实名通过后自动建立信用档案' }}</div>

      <div v-if="detail.nextLevelScore" class="credit-hero__next">
        距离「{{ levelNameOf(detail.nextLevelScore) }}」还差
        <strong>{{ detail.nextLevelGap }}</strong> 分
      </div>
      <div v-else-if="loaded" class="credit-hero__next credit-hero__next--top">
        已是最高等级，继续保持按时履约
      </div>

      <div class="credit-hero__foot">
        <span>分数区间 {{ CREDIT_MIN }}-{{ CREDIT_MAX }}</span>
        <span>评估时间 {{ today }}</span>
      </div>
    </div>

    <!-- 五档刻度：让人一眼知道自己站在哪一段 -->
    <div class="section">
      <div class="card credit-scale">
        <div class="credit-scale__bar">
          <span
            v-for="seg in CREDIT_SEGMENTS"
            :key="seg.name"
            class="credit-scale__seg"
            :class="{ 'credit-scale__seg--on': activeSegment === seg.name }"
            :style="{ background: seg.color }"
          />
        </div>
        <div class="credit-scale__labels">
          <span
            v-for="seg in CREDIT_SEGMENTS"
            :key="seg.name"
            :class="{ 'credit-scale__label--on': activeSegment === seg.name }"
          >
            {{ seg.name }}
          </span>
        </div>
        <p class="muted credit-scale__tip">
          {{ levelRangeText }}。按时完成交易、按时付款会加分；被查实的违规内容和违约会扣分。
        </p>
      </div>
    </div>

    <!-- 明细：游标分页，滑到底自动续 -->
    <div class="section">
      <div class="section__title">
        <span>信用记录</span>
        <span class="muted credit__count" v-if="logs.length">{{ logs.length }} 条记录</span>
      </div>
      <div class="card credit-logs">
        <van-list
          v-model:loading="loading"
          :finished="finished"
          finished-text="没有更多记录了"
          :error.sync="listError"
          error-text="加载失败，点击重试"
          @load="onLoad"
        >
          <div v-for="(item, index) in logs" :key="item.id || index" class="credit-log">
            <span class="credit-log__icon" :style="{ background: deltaTone(item.delta).bg, color: deltaTone(item.delta).color }">
              <van-icon :name="deltaTone(item.delta).icon" />
            </span>
            <div class="credit-log__main">
              <div class="credit-log__reason">{{ item.reason || bizName(item.bizType) }}</div>
              <div class="muted credit-log__time">{{ creditTimeText(item.createTime) }} · 变动后 {{ item.afterScore }} 分</div>
            </div>
            <span class="credit-log__delta" :class="{ 'credit-log__delta--minus': Number(item.delta) < 0 }">
              {{ formatDelta(item.delta) }}
            </span>
          </div>
        </van-list>
        <div v-if="isEmpty" class="credit-logs__empty muted">
          还没有分数变动记录。完成一笔交易或实名认证后，这里会留下痕迹。
        </div>
      </div>
    </div>

    <!-- 规则表直接由后端下发，改规则不用改前端 -->
    <div class="section">
      <div class="section__title">
        <span>如何提升信用分</span>
      </div>
      <div class="card credit-rules">
        <div v-for="rule in rules" :key="rule.code" class="credit-rule">
          <span class="credit-rule__icon" :style="{ background: ruleTone(rule.code).bg, color: ruleTone(rule.code).color }">
            <van-icon :name="ruleTone(rule.code).icon" />
          </span>
          <div class="credit-rule__main">
            <div class="credit-rule__name">{{ rule.name }}</div>
            <div class="muted credit-rule__desc">{{ rule.desc }}</div>
          </div>
          <span class="credit-rule__delta" :class="{ 'credit-rule__delta--minus': Number(rule.delta) < 0 }">
            {{ formatDelta(rule.delta) }}
          </span>
        </div>
      </div>
    </div>

    <p class="credit__footer">
      信用分由认证信息、交易履约、内容合规共同决定，区间 {{ CREDIT_MIN }}-{{ CREDIT_MAX }} 分。<br />
      分数随认证与交易履约实时变化，每条变动都会在上面的记录里留痕。
    </p>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getCreditDetail } from '@/api/user'
import {
  CREDIT_MAX,
  CREDIT_MIN,
  CREDIT_SEGMENTS,
  FALLBACK_RULES,
  creditTimeText,
  deltaTone,
  formatDelta,
  levelNameOf,
  ringDashOf,
  ruleTone
} from '@/utils/credit'

const router = useRouter()

const detail = ref({})
const rules = ref([])
const logs = ref([])
const cursor = ref('')
const loading = ref(false)
const finished = ref(false)
const listError = ref(false)
const loaded = ref(false)

const score = computed(() => Number(detail.value.score || 0))
const today = computed(() => {
  const now = new Date()
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const day = String(now.getDate()).padStart(2, '0')
  return `${now.getFullYear()}-${month}-${day}`
})

const ringDash = computed(() => ringDashOf(score.value))

const activeSegment = computed(() => {
  if (!loaded.value) return ''
  return CREDIT_SEGMENTS.find((seg) => score.value >= seg.min && score.value <= seg.max)?.name || ''
})

const levelRangeText = computed(() => {
  const seg = CREDIT_SEGMENTS.find((item) => item.name === activeSegment.value)
  if (!seg) return '实名通过后从 600 分起步，属于「良好」'
  return `你当前在「${seg.name}」段（${seg.min}-${seg.max} 分）`
})

const isEmpty = computed(() => loaded.value && !loading.value && !logs.value.length)

async function onLoad() {
  listError.value = false
  try {
    const data = await getCreditDetail({ cursor: cursor.value || undefined, size: 20 })
    detail.value = {
      score: data?.score ?? 0,
      level: data?.level || '',
      levelDesc: data?.levelDesc || '',
      nextLevelScore: data?.nextLevelScore ?? null,
      nextLevelGap: data?.nextLevelGap ?? 0
    }
    if (data?.rules?.length) rules.value = data.rules
    else if (!rules.value.length) rules.value = FALLBACK_RULES
    const rows = data?.logs || []
    logs.value = cursor.value ? [...logs.value, ...rows] : rows
    cursor.value = data?.nextCursor || ''
    finished.value = !data?.hasMore
    loaded.value = true
  } catch (e) {
    listError.value = true
    finished.value = true
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.credit {
  padding-bottom: 40px;
}

.section__title {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin: 0 4px 8px;
  font-size: 14px;
  font-weight: 600;
}

.credit-hero {
  position: relative;
  margin: 12px 16px 0;
  padding: 22px 18px 16px;
  border-radius: 22px;
  text-align: center;
  color: #fff;
  background: linear-gradient(150deg, #ff9a63 0%, #f4511e 55%, #d63d0d 100%);
  box-shadow: 0 16px 36px rgba(244, 81, 30, 0.28);
  overflow: hidden;
}

.credit-hero__orb {
  position: absolute;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.14);
  pointer-events: none;
}

.credit-hero__orb--one {
  width: 150px;
  height: 150px;
  right: -40px;
  top: -50px;
}

.credit-hero__orb--two {
  width: 90px;
  height: 90px;
  left: -30px;
  bottom: -30px;
  background: rgba(255, 255, 255, 0.09);
}

.credit-hero__ring {
  position: relative;
  width: 168px;
  height: 168px;
  margin: 0 auto;
}

.credit-hero__svg {
  width: 100%;
  height: 100%;
  display: block;
}

.credit-hero__score {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
}

.credit-hero__score strong {
  font-size: 44px;
  line-height: 1;
  font-weight: 700;
  letter-spacing: 1px;
  font-variant-numeric: tabular-nums;
}

.credit-hero__score span {
  font-size: 11px;
  letter-spacing: 3px;
  opacity: 0.85;
}

.credit-hero__level {
  margin-top: 6px;
  font-size: 19px;
  font-weight: 700;
  letter-spacing: 2px;
}

.credit-hero__desc {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.6;
  opacity: 0.9;
}

.credit-hero__next {
  display: inline-block;
  margin-top: 10px;
  padding: 4px 12px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.2);
  font-size: 12px;
}

.credit-hero__next strong {
  font-size: 14px;
  font-weight: 700;
}

.credit-hero__next--top {
  background: rgba(255, 255, 255, 0.26);
}

.credit-hero__foot {
  display: flex;
  justify-content: space-between;
  margin-top: 14px;
  padding-top: 10px;
  border-top: 1px solid rgba(255, 255, 255, 0.22);
  font-size: 11px;
  opacity: 0.82;
}

.credit-scale {
  padding: 14px;
}

.credit-scale__bar {
  display: flex;
  gap: 3px;
  height: 8px;
  border-radius: 999px;
  overflow: hidden;
}

.credit-scale__seg {
  flex: 1;
  opacity: 0.45;
  transition: opacity 0.2s ease;
}

.credit-scale__seg--on {
  opacity: 1;
}

.credit-scale__labels {
  display: flex;
  margin-top: 6px;
  font-size: 11px;
  color: var(--mida-text-weak);
}

.credit-scale__labels span {
  flex: 1;
  text-align: center;
}

.credit-scale__label--on {
  color: var(--mida-primary-deep);
  font-weight: 600;
}

.credit-scale__tip {
  margin: 10px 0 0;
  font-size: 11px;
  line-height: 1.6;
}

.credit-logs,
.credit-rules {
  padding: 4px 14px;
}

.credit-log {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 0;
}

.credit-log + .credit-log,
.credit-rule + .credit-rule {
  border-top: 1px solid #f2f3f5;
}

.credit-log__icon,
.credit-rule__icon {
  width: 32px;
  height: 32px;
  border-radius: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
  flex: none;
}

.credit-log__main,
.credit-rule__main {
  flex: 1;
  min-width: 0;
}

.credit-log__reason {
  font-size: 14px;
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.credit-log__time {
  margin-top: 3px;
  font-size: 11px;
}

.credit-log__delta {
  font-size: 16px;
  font-weight: 700;
  color: var(--mida-primary-deep);
  font-variant-numeric: tabular-nums;
}

.credit-log__delta--minus {
  color: var(--mida-danger);
}

.credit-logs__empty {
  padding: 18px 4px 22px;
  font-size: 12px;
  line-height: 1.6;
  text-align: center;
}

.credit-rule {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 11px 0;
}

.credit-rule__name {
  font-size: 13px;
  font-weight: 600;
}

.credit-rule__desc {
  margin-top: 3px;
  font-size: 11px;
  line-height: 1.55;
}

.credit-rule__delta {
  font-size: 13px;
  font-weight: 700;
  color: var(--mida-primary-deep);
  flex: none;
  padding-top: 2px;
}

.credit-rule__delta--minus {
  color: var(--mida-danger);
}

.credit__count {
  font-size: 12px;
  font-weight: 400;
}

.credit__footer {
  margin: 18px 24px 0;
  text-align: center;
  font-size: 11px;
  line-height: 1.7;
  color: #b0b6bf;
}
</style>
