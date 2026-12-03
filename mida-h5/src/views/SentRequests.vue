<template>
  <div class="page sent-requests">
    <van-nav-bar title="等待回应" left-arrow fixed placeholder @click-left="router.back()">
      <template #right>
        <span class="sent-requests__link" @click="router.push('/friends')">我的搭子</span>
      </template>
    </van-nav-bar>

    <div class="section">
      <p class="muted sent-requests__tip">
        这里是你主动加过、对方还没回应的搭子申请。对方点“同意”后你们就是搭子，会自动出现在“我的搭子”里。
      </p>
    </div>

    <div class="section">
      <van-loading v-if="loading" class="sent-requests__loading" size="20">加载中…</van-loading>
      <van-empty v-else-if="!rows.length" description="没有等待回应的申请" />
      <div v-else class="card sent-list">
        <div v-for="item in rows" :key="item.userId" class="sent-row">
          <UserAvatar :src="item.avatarUrl || ''" :name="item.nickname" :size="46" />
          <div class="sent-row__main">
            <div class="sent-row__name">
              <span>{{ item.nickname || `用户 ${item.userId}` }}</span>
              <van-tag v-if="item.authLevel" size="mini" plain type="primary">L{{ item.authLevel }}</van-tag>
            </div>
            <div class="muted sent-row__sub">已发出申请，等对方回应{{ timeText(item.createdAt) }}</div>
          </div>
          <van-tag plain type="warning" size="medium">等待中</van-tag>
        </div>
      </div>
    </div>

    <TabBar />
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import TabBar from '@/components/TabBar.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import { listSentFriendRequests } from '@/api/friend'
import { shortTimeText } from '@/utils/time'

const router = useRouter()
const rows = ref([])
const loading = ref(false)

onMounted(load)

async function load() {
  loading.value = true
  try {
    const list = await listSentFriendRequests()
    rows.value = Array.isArray(list) ? list : []
  } catch (e) {
    rows.value = []
  } finally {
    loading.value = false
  }
}

function timeText(value) {
  const text = shortTimeText(value)
  return text ? ` · ${text}` : ''
}
</script>

<style scoped>
.sent-requests__link {
  color: var(--mida-primary);
  font-size: 13px;
}

.sent-requests__tip {
  margin: 0 4px;
  line-height: 1.6;
}

.sent-requests__loading {
  padding: 24px 0;
  text-align: center;
}

.sent-list {
  padding: 0;
}

.sent-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px;
}

.sent-row + .sent-row {
  border-top: 1px solid var(--mida-line, #f0f0f0);
}

.sent-row__main {
  flex: 1;
  min-width: 0;
}

.sent-row__name {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 15px;
  font-weight: 600;
}

.sent-row__sub {
  margin-top: 4px;
  font-size: 12px;
}
</style>
