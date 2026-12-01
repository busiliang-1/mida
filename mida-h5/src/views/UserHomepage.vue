<template>
  <div class="page homepage">
    <van-nav-bar title="个人主页" left-arrow fixed placeholder @click-left="router.back()">
      <template #right>
        <span v-if="isSelf" class="homepage__edit-link" @click="openEditor">编辑主页</span>
      </template>
    </van-nav-bar>

    <StateView :loading="loading" :error="error" :empty="false" @retry="load">
      <template v-if="homepage">
        <div class="section homepage__hero-wrap">
          <div class="homepage__hero" :style="{ background: theme.background }">
            <span class="homepage__orb homepage__orb--one" />
            <span class="homepage__orb homepage__orb--two" />

            <div class="homepage__identity">
              <UserAvatar
                :src="homepage.avatarUrl || ''"
                :name="homepage.nickname || '搭子'"
                :size="70"
                class="homepage__avatar"
              />
              <div class="homepage__identity-main">
                <div class="homepage__name-row">
                  <strong>{{ homepage.nickname || `用户 ${homepage.userId}` }}</strong>
                  <van-tag type="primary" plain round>L{{ homepage.authLevel || 1 }}</van-tag>
                </div>
                <p class="homepage__signature">
                  {{ homepage.config?.signature || '还没写签名，先看看 TA 的动态吧。' }}
                </p>
              </div>
            </div>

            <div class="homepage__stats">
              <div>
                <strong>{{ homepage.followingCount || 0 }}</strong>
                <span>关注</span>
              </div>
              <div>
                <strong>{{ homepage.followerCount || 0 }}</strong>
                <span>粉丝</span>
              </div>
              <div>
                <strong>{{ homepage.posts?.length || 0 }}</strong>
                <span>动态</span>
              </div>
              <div>
                <strong>{{ homepage.goods?.length || 0 }}</strong>
                <span>闲置</span>
              </div>
            </div>

            <div class="homepage__actions">
              <van-button
                v-if="!isSelf"
                size="small"
                round
                :type="following ? 'default' : 'primary'"
                :plain="following"
                :loading="followLoading"
                @click="toggleFollow"
              >
                {{ following ? '已关注' : '+ 关注' }}
              </van-button>
              <van-button v-else size="small" round plain type="primary" icon="edit" @click="goPublish">
                发动态
              </van-button>
              <van-button v-if="!isSelf" size="small" round plain icon="chat-o" @click="goChat">
                打招呼
              </van-button>
            </div>
          </div>
        </div>

        <div v-if="isSelf" class="section homepage__self-tools">
          <div class="card homepage__tools">
            <button type="button" @click="openEditor">
              <van-icon name="setting-o" />
              <span>主页配置</span>
            </button>
            <button type="button" @click="router.push('/value-added')">
              <van-icon name="upgrade" />
              <span>增值服务</span>
            </button>
            <button type="button" @click="router.push('/split')">
              <van-icon name="balance-pay" />
              <span>费用分摊</span>
            </button>
          </div>
        </div>

        <div class="section homepage__content">
          <div class="homepage__tabs">
            <button
              type="button"
              :class="{ 'is-active': activeTab === 'posts' }"
              @click="activeTab = 'posts'"
            >
              动态 <span>{{ homepage.posts?.length || 0 }}</span>
            </button>
            <button
              type="button"
              :class="{ 'is-active': activeTab === 'goods' }"
              @click="activeTab = 'goods'"
            >
              闲置 <span>{{ homepage.goods?.length || 0 }}</span>
            </button>
          </div>

          <div v-if="activeTab === 'posts'" class="homepage__grid">
            <PostCard
              v-for="post in homepage.posts"
              :key="post.postId"
              :post="post"
              :show-author="false"
              :actions="false"
              @open="router.push(`/post/${post.postId}`)"
            />
            <div v-if="!homepage.posts?.length" class="homepage__empty card">
              <van-empty :description="isSelf ? '你还没发过动态，发一条试试' : 'TA 还没有发过动态'" />
              <van-button v-if="isSelf" size="small" type="primary" plain @click="goPublish">发动态</van-button>
            </div>
          </div>

          <div v-else class="homepage__goods">
            <div
              v-for="goods in homepage.goods"
              :key="goods.goodsId"
              class="card homepage__goods-card"
              @click="router.push(`/market/${goods.goodsId}`)"
            >
              <div class="homepage__goods-cover">
                <van-image v-if="goods.images?.[0]" :src="goods.images[0]" fit="cover" />
                <van-icon v-else name="shop-o" />
              </div>
              <div class="homepage__goods-main">
                <strong>{{ goods.title }}</strong>
                <span class="muted">{{ goods.category || '闲置' }}</span>
                <div class="homepage__goods-price">¥{{ Number(goods.price || 0).toFixed(2) }}</div>
              </div>
            </div>
            <div v-if="!homepage.goods?.length" class="homepage__empty card">
              <van-empty :description="isSelf ? '还没有在售闲置，去发一件' : 'TA 还没有在售闲置'" />
              <van-button
                v-if="isSelf"
                size="small"
                type="primary"
                plain
                @click="router.push('/market/publish')"
              >
                卖闲置
              </van-button>
            </div>
          </div>
        </div>
      </template>
    </StateView>

    <van-popup v-model:show="editorVisible" position="bottom" round :style="{ maxHeight: '86vh' }">
      <div class="homepage-editor">
        <div class="homepage-editor__head">
          <strong>编辑主页</strong>
          <van-icon name="cross" @click="editorVisible = false" />
        </div>

        <div class="homepage-editor__field">
          <label>个性签名</label>
          <van-field
            v-model="editSignature"
            type="textarea"
            rows="2"
            autosize
            maxlength="100"
            show-word-limit
            placeholder="一句话介绍自己，比如“周末都在球场”"
          />
        </div>

        <div class="homepage-editor__field">
          <label>主页封面</label>
          <div class="homepage-editor__themes">
            <button
              v-for="item in COVER_THEMES"
              :key="item.key"
              type="button"
              :class="{ 'is-active': editTheme === item.key }"
              :style="{ background: item.background }"
              @click="editTheme = item.key"
            >
              <span>{{ item.name }}</span>
              <van-icon v-if="editTheme === item.key" name="success" />
            </button>
          </div>
        </div>

        <div class="homepage-editor__field">
          <label>内容顺序</label>
          <div class="homepage-editor__orders">
            <button
              type="button"
              :class="{ 'is-active': editOrder === 'posts-first' }"
              @click="editOrder = 'posts-first'"
            >
              <strong>动态在前</strong>
              <span>先看日常，再看闲置</span>
            </button>
            <button
              type="button"
              :class="{ 'is-active': editOrder === 'goods-first' }"
              @click="editOrder = 'goods-first'"
            >
              <strong>闲置在前</strong>
              <span>先看货，再看动态</span>
            </button>
          </div>
        </div>

        <div class="homepage-editor__foot">
          <van-button block round type="primary" :loading="saving" @click="saveConfig">保存</van-button>
        </div>
      </div>
    </van-popup>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import StateView from '@/components/StateView.vue'
import PostCard from '@/components/PostCard.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import { followUser, getUserHomepage, unfollowUser, updateHomepageConfig } from '@/api/social'
import {
  COVER_THEMES,
  coverThemeOf,
  homepageOrderOf,
  orderModules
} from '@/constants/social'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const homepage = ref(null)
const loading = ref(false)
const error = ref(null)
const following = ref(false)
const followLoading = ref(false)
const activeTab = ref('posts')
const editorVisible = ref(false)
const saving = ref(false)
const editSignature = ref('')
const editTheme = ref(COVER_THEMES[0].key)
const editOrder = ref('posts-first')

const viewedUserId = computed(() => String(route.params.id || ''))
const isSelf = computed(() => viewedUserId.value && viewedUserId.value === String(userStore.userId || ''))
const theme = computed(() => coverThemeOf(homepage.value?.config?.coverKey))

async function load() {
  loading.value = true
  error.value = null
  try {
    const data = await getUserHomepage(viewedUserId.value)
    homepage.value = data
    following.value = Boolean(data?.following)
    activeTab.value = homepageOrderOf(data?.config) === 'goods-first' ? 'goods' : 'posts'
  } catch (e) {
    error.value = e
  } finally {
    loading.value = false
  }
}

async function toggleFollow() {
  if (!homepage.value || followLoading.value) return
  followLoading.value = true
  try {
    const result = following.value
      ? await unfollowUser(homepage.value.userId)
      : await followUser(homepage.value.userId)
    following.value = Boolean(result?.followed ?? !following.value)
    homepage.value.followerCount = Math.max(
      0,
      Number(homepage.value.followerCount || 0) + (following.value ? 1 : -1)
    )
    showToast(following.value ? '已关注' : '已取消关注')
  } catch (e) {
    showToast(e.message || '关注失败')
  } finally {
    followLoading.value = false
  }
}

function openEditor() {
  if (Number(userStore.authLevel || 1) < 2) {
    showToast('编辑主页需要 L2 实名认证')
    return
  }
  editSignature.value = homepage.value?.config?.signature || ''
  editTheme.value = homepage.value?.config?.coverKey || COVER_THEMES[0].key
  editOrder.value = homepageOrderOf(homepage.value?.config)
  editorVisible.value = true
}

async function saveConfig() {
  saving.value = true
  try {
    const modules = orderModules(editOrder.value)
    await updateHomepageConfig({
      coverKey: editTheme.value,
      signature: editSignature.value.trim(),
      modulesJson: { modules, order: modules }
    })
    homepage.value.config = {
      ...(homepage.value.config || {}),
      coverKey: editTheme.value,
      signature: editSignature.value.trim(),
      modulesJson: { modules, order: modules }
    }
    editorVisible.value = false
    showToast('主页已更新')
  } catch (e) {
    showToast(e.message || '保存失败')
  } finally {
    saving.value = false
  }
}

function goPublish() {
  router.push('/post/publish')
}

function goChat() {
  showToast('后端没有创建单聊接口，去消息页找 TA 吧')
  router.push('/sessions')
}

onMounted(load)

watch(
  () => route.params.id,
  (id, oldId) => {
    if (String(id) !== String(oldId)) {
      homepage.value = null
      load()
    }
  }
)
</script>

<style scoped>
.homepage {
  padding-bottom: 24px;
}

.homepage__edit-link {
  font-size: 12px;
  color: var(--mida-primary-deep);
}

.homepage__hero-wrap {
  padding-top: 14px;
}

.homepage__hero {
  position: relative;
  overflow: hidden;
  padding: 20px 18px 16px;
  border-radius: 20px;
  color: #fff;
  box-shadow: 0 14px 32px rgba(244, 81, 30, 0.18);
}

.homepage__orb {
  position: absolute;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.18);
  pointer-events: none;
}

.homepage__orb--one {
  width: 120px;
  height: 120px;
  right: -26px;
  top: -52px;
}

.homepage__orb--two {
  width: 52px;
  height: 52px;
  right: 70px;
  bottom: 62px;
  background: rgba(255, 255, 255, 0.12);
}

.homepage__identity {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: flex-start;
  gap: 13px;
}

.homepage__avatar {
  box-shadow: 0 0 0 4px rgba(255, 255, 255, 0.42);
}

.homepage__identity-main {
  flex: 1;
  min-width: 0;
  padding-top: 2px;
}

.homepage__name-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.homepage__name-row strong {
  font-size: 20px;
  letter-spacing: 0.2px;
}

.homepage__signature {
  margin: 7px 0 0;
  font-size: 12.5px;
  line-height: 1.6;
  opacity: 0.88;
  word-break: break-word;
}

.homepage__stats {
  position: relative;
  z-index: 1;
  display: flex;
  margin-top: 18px;
  padding-top: 12px;
  border-top: 1px solid rgba(255, 255, 255, 0.26);
}

.homepage__stats > div {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.homepage__stats strong {
  font-size: 18px;
  line-height: 1.2;
}

.homepage__stats span {
  font-size: 11px;
  opacity: 0.76;
}

.homepage__actions {
  position: relative;
  z-index: 1;
  display: flex;
  gap: 8px;
  margin-top: 14px;
}

.homepage__actions :deep(.van-button) {
  min-width: 92px;
}

.homepage__actions :deep(.van-button--default) {
  background: rgba(255, 255, 255, 0.92);
  border-color: transparent;
  color: #626a75;
}

.homepage__self-tools {
  padding-top: 12px;
}

.homepage__tools {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  padding: 6px;
}

.homepage__tools button {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  padding: 9px 4px;
  border: none;
  border-radius: 10px;
  background: transparent;
  color: #4e5969;
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
}

.homepage__tools button:hover {
  background: #fff6f0;
  color: var(--mida-primary-deep);
}

.homepage__tools .van-icon {
  font-size: 18px;
  color: var(--mida-primary);
}

.homepage__content {
  padding-top: 4px;
}

.homepage__tabs {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.homepage__tabs button {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 7px 14px;
  border: 1px solid rgba(31, 35, 41, 0.07);
  border-radius: 999px;
  background: #fff;
  color: #4e5969;
  font-size: 13px;
  font-family: inherit;
  cursor: pointer;
}

.homepage__tabs button.is-active {
  border-color: transparent;
  background: linear-gradient(135deg, #ff8a5c, #f4511e);
  color: #fff;
}

.homepage__tabs span {
  font-size: 11px;
  opacity: 0.72;
}

.homepage__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.homepage__grid .homepage__empty {
  grid-column: 1 / -1;
}

.homepage__goods {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.homepage__goods-card {
  display: flex;
  gap: 12px;
  padding: 10px;
  cursor: pointer;
}

.homepage__goods-cover {
  flex: none;
  width: 88px;
  height: 88px;
  border-radius: 10px;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f2f3f5;
  color: #c2c7ce;
  font-size: 28px;
}

.homepage__goods-cover :deep(.van-image) {
  width: 100%;
  height: 100%;
}

.homepage__goods-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.homepage__goods-main strong {
  font-size: 14px;
  line-height: 1.4;
}

.homepage__goods-price {
  margin-top: auto;
  color: var(--mida-primary-deep);
  font-size: 18px;
  font-weight: 700;
}

.homepage__empty {
  text-align: center;
}

.homepage-editor {
  padding: 16px 18px calc(16px + env(safe-area-inset-bottom));
}

.homepage-editor__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.homepage-editor__head strong {
  font-size: 17px;
}

.homepage-editor__head .van-icon {
  font-size: 18px;
  color: #86909c;
  cursor: pointer;
}

.homepage-editor__field {
  margin-bottom: 16px;
}

.homepage-editor__field > label {
  display: block;
  margin-bottom: 7px;
  font-size: 13px;
  font-weight: 600;
}

.homepage-editor__field :deep(.van-cell) {
  padding: 8px 10px;
  border-radius: 10px;
  background: #f5f6f8;
}

.homepage-editor__field :deep(.van-field__control) {
  font-size: 13px;
}

.homepage-editor__themes {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}

.homepage-editor__themes button {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 52px;
  padding: 0 12px;
  border: 2px solid transparent;
  border-radius: 10px;
  color: #fff;
  font-size: 12px;
  font-family: inherit;
  cursor: pointer;
}

.homepage-editor__themes button.is-active {
  border-color: #1f2329;
}

.homepage-editor__orders {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}

.homepage-editor__orders button {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 3px;
  padding: 11px 12px;
  border: 1px solid var(--mida-border);
  border-radius: 10px;
  background: #fff;
  text-align: left;
  font-family: inherit;
  cursor: pointer;
}

.homepage-editor__orders button strong {
  font-size: 13px;
}

.homepage-editor__orders button span {
  font-size: 11px;
  color: var(--mida-text-weak);
}

.homepage-editor__orders button.is-active {
  border-color: var(--mida-primary);
  background: #fff6f0;
}

.homepage-editor__foot {
  margin-top: 8px;
}

@media (max-width: 420px) {
  .homepage__grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
