<template>
  <div class="page follow-list">
    <van-nav-bar title="关注与粉丝" left-arrow fixed placeholder @click-left="router.back()" />

    <van-tabs v-model:active="tab" sticky @change="onTabChange">
      <van-tab title="我的关注" name="following" />
      <van-tab title="我的粉丝" name="followers" />
    </van-tabs>

    <div class="section">
      <CursorList
        ref="listRef"
        :fetcher="fetchPage"
        row-key="userId"
        :empty-text="tab === 'following' ? '还没有关注任何人，去广场看看' : '还没有粉丝，多发几条动态'"
      >
        <template #item="{ item }">
          <div class="card follow-item" @click="openUser(item)">
            <UserAvatar :src="item.avatarUrl || ''" :name="item.nickname" :size="46" />
            <div class="follow-item__main">
              <div class="follow-item__name">
                <span>{{ item.nickname || `用户 ${item.userId}` }}</span>
                <van-tag v-if="item.authLevel" size="mini" plain type="primary">L{{ item.authLevel }}</van-tag>
              </div>
              <div class="muted follow-item__sub">{{ subText(item) }}</div>
            </div>
            <van-button
              size="mini"
              round
              :plain="isFollowing(item)"
              :type="isFollowing(item) ? 'default' : 'primary'"
              :loading="acting === item.userId"
              @click.stop="toggleFollow(item)"
            >
              {{ isFollowing(item) ? '已关注' : '+ 关注' }}
            </van-button>
          </div>
        </template>
      </CursorList>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showSuccessToast, showToast } from 'vant'
import CursorList from '@/components/CursorList.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import { listFollowers, listFollowing } from '@/api/user'
import { followUser, unfollowUser } from '@/api/social'

const router = useRouter()
const route = useRoute()
const tab = ref(route.query.tab === 'followers' ? 'followers' : 'following')
const listRef = ref(null)
const acting = ref('')
/** 本地覆盖一次关注状态，避免点完要整页刷新才变 */
const localFollow = ref({})

function fetchPage({ cursor, size }) {
  return tab.value === 'followers' ? listFollowers({ cursor, size }) : listFollowing({ cursor, size })
}

function onTabChange() {
  listRef.value?.refresh()
}

function isFollowing(item) {
  const key = String(item.userId)
  if (key in localFollow.value) return localFollow.value[key]
  return Boolean(item.following)
}

function subText(item) {
  const bits = []
  if (item.mutual) bits.push('互相关注')
  else if (item.followedBy) bits.push('关注了你')
  if (item.gender === 1) bits.push('男')
  if (item.gender === 2) bits.push('女')
  return bits.join(' · ') || '暂无简介'
}

async function toggleFollow(item) {
  const key = String(item.userId)
  acting.value = item.userId
  try {
    if (isFollowing(item)) {
      await unfollowUser(item.userId)
      localFollow.value = { ...localFollow.value, [key]: false }
      showSuccessToast('已取消关注')
    } else {
      await followUser(item.userId)
      localFollow.value = { ...localFollow.value, [key]: true }
      showSuccessToast('已关注')
    }
  } catch (e) {
    showToast(e?.message || '操作失败')
  } finally {
    acting.value = ''
  }
}

function openUser(item) {
  router.push(`/user/${item.userId}`)
}
</script>

<style scoped>
.follow-item {
  display: flex;
  align-items: center;
  gap: 12px;
}

.follow-item__main {
  flex: 1;
  min-width: 0;
}

.follow-item__name {
  display: flex;
  align-items: center;
  gap: 6px;
  font-weight: 600;
  color: var(--mida-text-strong, #1f2329);
}

.follow-item__sub {
  margin-top: 4px;
  font-size: 12px;
}
</style>
