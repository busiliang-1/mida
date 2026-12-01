<template>
  <div class="page swipe">
    <van-nav-bar title="心动滑卡" left-arrow fixed placeholder @click-left="router.back()" />

    <div class="section">
      <StateView
        :loading="loading"
        :error="error"
        :empty="!loading && !error && !current"
        empty-text="附近没有更多可滑的人了，稍后再来或扩大半径"
        @retry="loadCandidates"
      >
        <div
          v-if="current"
          class="swipe-card card"
          :style="cardStyle"
          @touchstart="onTouchStart"
          @touchmove.prevent="onTouchMove"
          @touchend="onTouchEnd"
        >
          <div class="swipe-card__head">
            <div class="swipe-card__name">
              {{ current.nickname || current.userId }}
              <van-tag size="mini" plain type="primary">L{{ current.authLevel }}</van-tag>
            </div>
            <span class="muted">{{ current.distance || '附近' }}</span>
          </div>
          <div class="swipe-card__body">
            <div class="swipe-card__sign">{{ current.signature || '这个人还没有写签名' }}</div>
            <div class="muted">剩余滑动次数：{{ remainQuota ?? '—' }}</div>
          </div>
          <div class="swipe-card__link" @click="cardShow = true">查看名片 ›</div>
          <div class="swipe-card__hint muted">左右拖动卡片，或点下面按钮</div>
          <div class="swipe-card__actions">
            <van-button round plain icon="cross" :disabled="submitting" @click="onSwipe(2)">跳过</van-button>
            <van-button round type="primary" icon="like-o" :loading="submitting" @click="onSwipe(1)">加搭子</van-button>
          </div>
        </div>
      </StateView>
    </div>

    <TabBar />

    <UserCardPopup
      v-model:show="cardShow"
      :user-id="String(current?.userId || '')"
      @swipe="onCardSwipe"
    />
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showDialog, showToast } from 'vant'
import StateView from '@/components/StateView.vue'
import TabBar from '@/components/TabBar.vue'
import UserCardPopup from '@/components/UserCardPopup.vue'
import { myMatches, nearbyUsers, swipe } from '@/api/match'
import { addFriendRequest } from '@/utils/friendRequests'

const router = useRouter()
const candidates = ref([])
const index = ref(0)
const loading = ref(false)
const error = ref(null)
const submitting = ref(false)
const remainQuota = ref(null)
const cardShow = ref(false)

const dragging = ref(false)
const offset = ref(0)
let startX = 0
let startY = 0
let locked = false

const THRESHOLD = 80

const current = computed(() => candidates.value[index.value] || null)
const cardStyle = computed(() => ({
  transform: `translateX(${offset.value}px) rotate(${offset.value / 24}deg)`,
  transition: dragging.value ? 'none' : 'transform 0.2s ease'
}))

function fetchPage({ cursor, size }) {
  return nearbyUsers({ cursor, size, radius: 3000 })
}

async function loadCandidates() {
  loading.value = true
  error.value = null
  try {
    const page = await fetchPage({ size: 20 })
    candidates.value = page?.list || []
    index.value = 0
    const matches = await myMatches({ size: 1 })
    remainQuota.value = matches?.remainQuota ?? null
  } catch (e) {
    error.value = e
    candidates.value = []
  } finally {
    loading.value = false
  }
}

async function onSwipe(action) {
  if (!current.value || submitting.value) return
  submitting.value = true
  try {
    const data = await swipe({ targetId: current.value.userId, action })
    if (data?.matched) {
      try {
        await showDialog({
          title: '你们成为搭子了',
          message: '对方也加了你，去聊聊吧',
          confirmButtonText: '去聊天'
        })
        if (data.sessionId) router.push(`/chat/${data.sessionId}`)
      } catch (e) {
        // 取消后继续滑下一位
      }
    } else if (Number(action) === 1) {
      addFriendRequest({ userId: current.value.userId, nickname: current.value.nickname })
      showToast('已发送搭子申请，等对方回应')
    }
    index.value += 1
    offset.value = 0
    if (remainQuota.value !== null && remainQuota.value > 0) remainQuota.value -= 1
  } catch (e) {
    offset.value = 0
  } finally {
    submitting.value = false
  }
}

function onTouchStart(event) {
  if (submitting.value) return
  const touch = event.touches[0]
  startX = touch.clientX
  startY = touch.clientY
  locked = false
  dragging.value = true
}

function onTouchMove(event) {
  if (!dragging.value) return
  const touch = event.touches[0]
  const dx = touch.clientX - startX
  const dy = touch.clientY - startY
  if (!locked) {
    if (Math.abs(dy) > Math.abs(dx)) {
      dragging.value = false
      offset.value = 0
      return
    }
    locked = Math.abs(dx) > 10
  }
  offset.value = dx
}

function onTouchEnd() {
  if (!dragging.value) return
  dragging.value = false
  const delta = offset.value
  offset.value = 0
  if (delta >= THRESHOLD) onSwipe(1)
  else if (delta <= -THRESHOLD) onSwipe(2)
}

function onCardSwipe() {
  cardShow.value = false
  onSwipe(1)
}

onMounted(loadCandidates)
</script>

<style scoped>
.swipe-card {
  padding: 18px 16px 16px;
  touch-action: pan-y;
  will-change: transform;
}

.swipe-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.swipe-card__name {
  font-size: 17px;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 6px;
}

.swipe-card__body {
  margin: 16px 0 8px;
  padding: 14px;
  border-radius: 10px;
  background: #f7f8fa;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.swipe-card__sign {
  font-size: 14px;
  line-height: 1.6;
  color: #4e5969;
  min-height: 44px;
}

.swipe-card__link {
  text-align: right;
  font-size: 12px;
  color: var(--mida-primary);
  padding: 4px 0;
}

.swipe-card__hint {
  text-align: center;
  padding: 6px 0 10px;
}

.swipe-card__actions {
  display: flex;
  justify-content: space-between;
  gap: 12px;
}
</style>
