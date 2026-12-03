<template>
  <div class="page notices">
    <van-nav-bar title="系统通知" left-arrow fixed placeholder @click-left="router.back()">
      <template #right>
        <span class="notices__all" @click="onReadAll">全部已读</span>
      </template>
    </van-nav-bar>

    <div class="section">
      <CursorList ref="listRef" :fetcher="fetchPage" row-key="id" empty-text="还没有通知">
        <template #item="{ item }">
          <div class="card notice" :class="{ 'notice--unread': Number(item.readFlag) === 0 }" @click="onOpen(item)">
            <div class="notice__head">
              <span class="notice__title">{{ parsed(item).title || '系统通知' }}</span>
              <span class="muted">{{ timeText(item.sentAt) }}</span>
            </div>
            <p class="notice__content">{{ parsed(item).content }}</p>
            <span v-if="Number(item.readFlag) === 0" class="notice__dot">未读</span>
          </div>
        </template>
      </CursorList>
    </div>

    <TabBar />
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import CursorList from '@/components/CursorList.vue'
import TabBar from '@/components/TabBar.vue'
import { listNotifications, markAllNotificationsRead, markNotificationRead } from '@/api/notify'
import { shortTimeText } from '@/utils/time'

const router = useRouter()
const listRef = ref(null)

async function fetchPage({ cursor, size }) {
  const data = await listNotifications({ cursor, size })
  return {
    list: data?.list || [],
    nextCursor: data?.nextCursor || '',
    hasMore: Boolean(data?.hasMore)
  }
}

/** payload 存的是 JSON 文本（{title, content, ref}），解析失败就原样显示 */
function parsed(item) {
  try {
    const body = JSON.parse(item?.payload || '{}')
    return { title: body.title || '', content: body.content || item?.payload || '' }
  } catch (e) {
    return { title: '', content: item?.payload || '' }
  }
}

function timeText(value) {
  return value ? shortTimeText(value) : ''
}

async function onOpen(item) {
  if (Number(item.readFlag) === 0) {
    try {
      await markNotificationRead(item.id)
      listRef.value?.patchItem((row) => row.id === item.id, () => ({ readFlag: 1 }))
    } catch (e) {
      // 标已读失败不影响查看内容
    }
  }
}

async function onReadAll() {
  try {
    await markAllNotificationsRead()
    listRef.value?.refresh()
  } catch (e) {
    // 静默失败，用户可再点一次
  }
}
</script>

<style scoped>
.notices__all {
  font-size: 12px;
  color: #ff5a1f;
}

.notice {
  position: relative;
  padding: 12px 14px;
}

.notice--unread {
  border-left: 3px solid #ff5a1f;
}

.notice__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.notice__title {
  font-size: 14px;
  font-weight: 600;
  color: var(--mida-text);
}

.notice__content {
  margin: 6px 0 0;
  font-size: 13px;
  line-height: 1.55;
  color: #5f5f5f;
}

.notice__dot {
  position: absolute;
  right: 14px;
  bottom: 10px;
  font-size: 10px;
  color: #ff5a1f;
  background: #fff1e8;
  border-radius: 999px;
  padding: 1px 8px;
}
</style>
