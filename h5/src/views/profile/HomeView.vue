<template>
  <div class="page">
    <van-nav-bar title="个人主页" left-arrow fixed placeholder @click-left="$router.back()">
      <template #right>
        <van-icon
          v-if="isSelf && showBridgeCheck"
          name="setting-o"
          size="18"
          @click="$router.push('/bridge-check')"
        />
      </template>
    </van-nav-bar>

    <div class="profile-head">
      <van-image
        v-if="avatar"
        :src="avatar"
        round
        width="64"
        height="64"
        class="profile-head__avatar"
      />
      <div v-else class="profile-head__avatar profile-head__avatar--fallback">{{ initial }}</div>

      <div class="profile-head__info">
        <div class="profile-head__name">
          {{ nickname }}
          <van-tag v-if="authLevel >= 3" type="primary" plain>L3 学生认证</van-tag>
          <van-tag v-else-if="authLevel >= 2" plain>已实名</van-tag>
        </div>
        <div class="profile-head__sig">{{ signature || '还没有写签名…' }}</div>
        <div v-if="metaLine" class="profile-head__meta">{{ metaLine }}</div>
      </div>

      <van-button
        v-if="!isSelf"
        size="small"
        :type="followed ? 'default' : 'primary'"
        round
        :loading="following"
        @click="onFollow"
      >
        {{ followed ? '已关注' : '关注' }}
      </van-button>
      <van-button v-else size="small" plain round @click="openSignatureEdit">编辑签名</van-button>
    </div>

    <template v-if="loaded">
      <!-- 按 #56 config.modulesJson 渲染：被关掉的模块不出现 -->
      <van-tabs v-model:active="active">
        <van-tab v-if="showPosts" title="发布" name="posts" />
        <van-tab v-if="showGoods" title="二手" name="goods" />
      </van-tabs>

      <div class="feed-columns" v-show="showPosts && active === 'posts'">
        <FeedCard v-for="item in data.posts" :key="item.postId" :item="item" @open="openPost" />
      </div>
      <div class="feed-columns" v-show="showGoods && active === 'goods'">
        <GoodsCard v-for="item in data.goods" :key="item.goodsId" :item="item" @open="openGoods" />
      </div>

      <van-empty
        v-if="showPosts && active === 'posts' && data.posts.length === 0"
        description="暂无发布"
      />
      <van-empty
        v-if="showGoods && active === 'goods' && data.goods.length === 0"
        description="暂无闲置"
      />
    </template>

    <van-loading v-else-if="loading" class="page-loading" vertical>加载中…</van-loading>
    <van-empty v-else description="未登录或资料加载失败" />

    <!-- 主页配置（#57）：仅本人可改签名 -->
    <van-dialog
      v-model:show="editVisible"
      title="编辑签名"
      show-cancel-button
      :before-close="onSaveSignature"
    >
      <van-field
        v-model="signatureDraft"
        type="textarea"
        rows="2"
        maxlength="100"
        show-word-limit
        placeholder="一句话介绍自己"
      />
    </van-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showSuccessToast } from 'vant'
import FeedCard from '@/components/FeedCard.vue'
import GoodsCard from '@/components/GoodsCard.vue'
import { getHomepage, toggleFollow, updateHomepageConfig } from '@/api/modules/content'
import { getUserCard } from '@/api/modules/user'
import { useUserStore } from '@/stores/user'
import type { HomepageData, UserProfile } from '@/api/types'
import { toastError } from '@/utils/error'
import { normalizeHomepageData, resolveHomepageModules } from '@/utils/homepage'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

// /user/me 是独立静态路由，没有 params.id；按路径判定本人，避免误走他人主页分支
const routeId = computed(() => String(route.params.id ?? (route.path === '/user/me' ? 'me' : '')))
const isSelf = computed(() => routeId.value === 'me')
// 自检页仅 dev/test 可见，与 router 的环境判断保持一致
const showBridgeCheck = import.meta.env.DEV || import.meta.env.MODE === 'test'

const active = ref('posts')
const followed = ref(false)
const following = ref(false)
const loading = ref(true)
const loaded = ref(false)

const data = ref<HomepageData>({ config: {}, posts: [], goods: [] })

/** 主页归属用户 ID：关注等写操作必须用它（此前他人主页是空串，会打成 /users//follows） */
const targetId = ref('')
const nickname = ref('')
const avatar = ref('')
const authLevel = ref(0)
const schoolName = ref('')
const distance = ref('')
const selfProfile = ref<UserProfile | null>(null)

const initial = computed(() => (nickname.value || '用').slice(0, 1))
const signature = computed(() => data.value.config?.signature ?? selfProfile.value?.signature ?? '')
const metaLine = computed(() => [schoolName.value, distance.value].filter(Boolean).join(' · '))

/** #56 的 modulesJson：兼容后端默认 {modules,order} 与前端布尔对象两种结构 */
const modules = computed(() => resolveHomepageModules(data.value.config?.modulesJson))
const showPosts = computed(() => modules.value.posts)
const showGoods = computed(() => modules.value.goods)

// 路由复用同一组件时 onMounted 不会重跑：监听 id 变化，清空旧状态后重新加载。
let loadEpoch = 0
async function load(): Promise<void> {
  const epoch = ++loadEpoch
  loading.value = true
  loaded.value = false
  data.value = normalizeHomepageData(null)
  targetId.value = ''
  nickname.value = ''
  avatar.value = ''
  authLevel.value = 0
  schoolName.value = ''
  distance.value = ''
  selfProfile.value = null
  followed.value = false
  active.value = 'posts'
  try {
    const id = routeId.value
    if (!id) return // 路由未给出用户 ID：直接落空态，不发 /users//card 这类请求
    if (id === 'me') {
      const profile = await userStore.ensureProfile()
      if (!profile) return // 未登录：finally 关闭 loading，落空态
      if (epoch !== loadEpoch) return
      selfProfile.value = profile
      targetId.value = profile.userId
      nickname.value = profile.nickname
      avatar.value = profile.avatarUrl ?? ''
      authLevel.value = profile.authLevel
      data.value = normalizeHomepageData(await getHomepage(profile.userId))
      loaded.value = true
      return
    }

    // 他人主页：#56 只返回 config/posts/goods，昵称/等级/学校取自 #9 名片
    const [cardRes, homeRes] = await Promise.allSettled([
      getUserCard(id),
      getHomepage(id),
    ])
    if (epoch !== loadEpoch) return
    if (cardRes.status === 'fulfilled') {
      const card = cardRes.value
      nickname.value = card.nickname
      authLevel.value = card.authLevel
      schoolName.value = card.schoolName ?? ''
      distance.value = card.distance ?? ''
      avatar.value = card.avatarUrl ?? ''
    } else {
      // 名片需 L2，等级不够时降级展示，不阻断主页渲染
      nickname.value = `用户 ${id.slice(-4)}`
    }
    if (homeRes.status === 'fulfilled') {
      data.value = normalizeHomepageData(homeRes.value)
    } else {
      // 主页数据失败也保留名片信息与空模块，不再卡在加载中
      toastError(homeRes.reason)
      data.value = normalizeHomepageData(null)
    }
    targetId.value = id
    loaded.value = true
  } catch (e) {
    if (epoch === loadEpoch) toastError(e)
  } finally {
    if (epoch !== loadEpoch) return
    loading.value = false
    // 发布模块被关掉时，默认落到「二手」tab，避免空白页
    if (!showPosts.value && showGoods.value) active.value = 'goods'
  }
}

watch(routeId, () => { void load() }, { immediate: true })

async function onFollow() {
  if (!targetId.value) return
  following.value = true
  try {
    const res = await toggleFollow(targetId.value)
    followed.value = res.followed
  } catch (e) {
    toastError(e)
  } finally {
    following.value = false
  }
}

const editVisible = ref(false)
const signatureDraft = ref('')

function openSignatureEdit() {
  signatureDraft.value = signature.value
  editVisible.value = true
}

async function onSaveSignature(action: string): Promise<boolean> {
  if (action !== 'confirm') return true
  const text = signatureDraft.value.trim()
  try {
    await updateHomepageConfig({ signature: text })
    data.value.config.signature = text
    if (selfProfile.value) selfProfile.value.signature = text
    showSuccessToast('签名已更新')
    return true
  } catch (e) {
    toastError(e)
    return false
  }
}

function openPost(id: string) {
  router.push(`/post/${id}`)
}
function openGoods(id: string) {
  router.push(`/goods/${id}`)
}
</script>

<style scoped>
.profile-head {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 20px 16px;
  background: linear-gradient(135deg, #ff9a76, #ffd0b5);
}
.profile-head__avatar {
  border: 2px solid #fff;
  background: #fff;
  flex-shrink: 0;
}
.profile-head__avatar--fallback {
  width: 64px;
  height: 64px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
  font-weight: 600;
  color: var(--mida-primary);
}
.profile-head__info {
  flex: 1;
  min-width: 0;
}
.profile-head__name {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 16px;
  font-weight: 600;
  color: #fff;
}
.profile-head__sig {
  margin-top: 6px;
  font-size: 13px;
  color: rgba(255, 255, 255, 0.9);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.profile-head__meta {
  margin-top: 4px;
  font-size: 12px;
  color: rgba(255, 255, 255, 0.85);
}
.page-loading {
  padding: 40px 0;
}
</style>
