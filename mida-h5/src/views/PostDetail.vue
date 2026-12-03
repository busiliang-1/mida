<template>
  <div class="page post-detail">
    <van-nav-bar title="动态详情" left-arrow fixed placeholder @click-left="router.back()" />

    <StateView :loading="loading" :error="error" :empty="false" @retry="load">
      <template v-if="post">
        <div class="section">
          <div class="card post-detail__card">
            <div class="post-detail__author">
              <UserAvatar
                :src="post.avatarUrl || ''"
                :name="post.nickname || '搭子'"
                :size="44"
                @click="openUser(post.userId)"
              />
              <div class="post-detail__who" @click="openUser(post.userId)">
                <strong>{{ post.nickname || `用户 ${post.userId}` }}</strong>
                <span>{{ formatPostTime(post.createTime) }}</span>
              </div>
              <van-tag v-if="auditTag" plain type="warning">{{ auditTag }}</van-tag>
              <van-icon v-if="isMine" name="ellipsis" class="post-detail__owner" @click="actionShow = true" />
              <van-button
                v-if="showFollow"
                size="small"
                :type="following ? 'default' : 'primary'"
                :plain="following"
                round
                :loading="followLoading"
                @click="toggleFollow"
              >
                {{ following ? '已关注' : '+ 关注' }}
              </van-button>
            </div>

            <p class="post-detail__content">{{ post.content }}</p>

            <div v-if="images.length" class="post-detail__images" :class="`post-detail__images--${Math.min(images.length, 3)}`">
              <van-image
                v-for="(image, index) in images"
                :key="image"
                :src="image"
                fit="cover"
                class="post-detail__image"
                @click="preview(index)"
              />
            </div>

            <div class="post-detail__actions">
              <button type="button" :class="{ 'is-on': post.liked }" @click="toggleLike">
                <van-icon :name="post.liked ? 'like' : 'like-o'" />
                {{ post.likeCount || 0 }} 赞
              </button>
              <button type="button" :class="{ 'is-on': post.collected }" @click="toggleCollect">
                <van-icon :name="post.collected ? 'star' : 'star-o'" />
                {{ post.collectCount || 0 }} 收藏
              </button>
              <span class="muted">{{ post.commentCount || 0 }} 条评论</span>
              <button
                v-if="!isMine"
                type="button"
                class="post-detail__report"
                @click="reportShow = true"
              >
                <van-icon name="warning-o" />
                举报该动态
              </button>
            </div>
          </div>
        </div>

        <div class="section post-detail__comments">
          <div class="card">
            <div class="post-detail__comments-head">
              <strong>评论</strong>
              <span class="muted">{{ post.commentCount || comments.length }} 条</span>
            </div>

            <StateView
              :loading="commentsLoading"
              :error="commentsError"
              :empty="comments.length === 0"
              empty-text="还没有人评论，来做第一个"
              @retry="loadComments(true)"
            >
              <div class="comment-list">
                <div v-for="item in commentThreads" :key="item.commentId" class="comment-thread">
                  <div class="comment-item" :class="{ 'is-replying': isReplying(item) }">
                    <UserAvatar :src="item.avatarUrl || ''" :name="item.nickname || '搭子'" :size="34" />
                    <div class="comment-item__body">
                      <div class="comment-item__head">
                        <strong>{{ item.nickname || `用户 ${item.userId}` }}</strong>
                        <span>{{ formatPostTime(item.createTime) }}</span>
                      </div>
                      <p>{{ item.content }}</p>
                      <div class="comment-item__foot">
                        <span v-if="Number(item.auditStatus) !== 1" class="comment-item__audit">审核中，仅自己可见</span>
                        <button type="button" class="comment-item__reply" @click="startReply(item)">
                          回复
                        </button>
                        <button
                          v-if="isMyComment(item)"
                          type="button"
                          class="comment-item__delete"
                          @click="removeComment(item)"
                        >
                          删除
                        </button>
                      </div>
                    </div>
                  </div>

                  <div v-if="item.replies.length" class="comment-replies">
                    <div v-for="reply in item.replies" :key="reply.commentId" class="comment-item comment-item--reply">
                      <UserAvatar :src="reply.avatarUrl || ''" :name="reply.nickname || '搭子'" :size="28" />
                      <div class="comment-item__body">
                        <div class="comment-item__head">
                          <strong>{{ reply.nickname || `用户 ${reply.userId}` }}</strong>
                          <span>{{ formatPostTime(reply.createTime) }}</span>
                        </div>
                        <p><span v-if="item.nickname" class="comment-item__to">@{{ item.nickname }}</span>{{ reply.content }}</p>
                        <span v-if="Number(reply.auditStatus) !== 1" class="comment-item__audit">审核中，仅自己可见</span>
                        <div v-if="isMyComment(reply)" class="comment-item__foot">
                          <button type="button" class="comment-item__delete" @click="removeComment(reply)">
                            删除
                          </button>
                        </div>
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            </StateView>

            <van-button
              v-if="commentHasMore"
              block
              size="small"
              plain
              type="primary"
              :loading="commentsLoading"
              class="post-detail__more"
              @click="loadComments(false)"
            >
              加载更多评论
            </van-button>
          </div>
        </div>
      </template>
    </StateView>

    <div class="post-detail__bar">
      <div v-if="replyTarget" class="post-detail__reply-tip">
        <span>回复 @{{ replyTarget.nickname || `用户 ${replyTarget.userId}` }}</span>
        <van-icon name="cross" @click="cancelReply" />
      </div>
      <div class="post-detail__bar-row">
        <van-field
          v-model="commentText"
          rows="1"
          autosize
          maxlength="500"
          :placeholder="replyTarget ? '回复这条评论，说点具体的' : '说点实在的，别只发“顶”'"
          class="post-detail__field"
        />
        <van-button size="small" type="primary" round :loading="commenting" @click="sendComment">
          发送
        </van-button>
      </div>
    </div>

    <!-- 作者本人：编辑 / 删除 -->
    <van-action-sheet
      v-model:show="actionShow"
      :actions="ownerActions"
      cancel-text="取消"
      @select="onOwnerAction"
    />
    <van-popup v-model:show="editShow" position="bottom" round>
      <div class="post-detail__edit">
        <div class="post-detail__edit-title">编辑动态</div>
        <van-field
          v-model="editContent"
          type="textarea"
          rows="4"
          maxlength="1000"
          show-word-limit
          placeholder="改完保存，会保留原来的发布时间"
        />
        <van-button type="primary" block round :loading="saving" @click="onSave">
          保存修改
        </van-button>
      </div>
    </van-popup>

    <ReportPopup v-model:show="reportShow" :target-type="2" :target-id="reportTargetId" />
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showConfirmDialog, showImagePreview, showToast } from 'vant'
import StateView from '@/components/StateView.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import ReportPopup from '@/components/ReportPopup.vue'
import {
  collectPost,
  createPostComment,
  deletePost,
  deletePostComment,
  followUser,
  getPost,
  getUserHomepage,
  likePost,
  listPostComments,
  uncollectPost,
  unfollowUser,
  unlikePost,
  updatePost
} from '@/api/social'
import { buildCommentThreads, formatPostTime, postAuditText } from '@/constants/social'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const post = ref(null)
const comments = ref([])
const commentCursor = ref('')
const commentHasMore = ref(false)
const commentText = ref('')
const replyTarget = ref(null)
const loading = ref(false)
const error = ref(null)
const commentsLoading = ref(false)
const commentsError = ref(null)
const commenting = ref(false)
const following = ref(false)
const followLoading = ref(false)
const reportShow = ref(false)

const images = computed(() =>
  Array.isArray(post.value?.images) ? post.value.images.filter(Boolean) : []
)
const reportTargetId = computed(() => (post.value?.postId ? String(post.value.postId) : ''))

const commentThreads = computed(() => buildCommentThreads(comments.value))
const auditTag = computed(() => {
  if (!post.value) return ''
  const status = Number(post.value.auditStatus)
  return status === 1 ? '' : postAuditText(status)
})
const showFollow = computed(() =>
  Boolean(post.value?.userId) && String(post.value.userId) !== String(userStore.userId || '')
)

// 作者本人操作（编辑 / 删除）
const isMine = computed(() =>
  Boolean(post.value?.userId) && String(post.value.userId) === String(userStore.userId || '')
)
const actionShow = ref(false)
const editShow = ref(false)
const editContent = ref('')
const saving = ref(false)
const ownerActions = [
  { name: '编辑正文', value: 'edit' },
  { name: '删除这条动态', value: 'delete', color: '#ee0a24' }
]

function onOwnerAction(action) {
  actionShow.value = false
  if (action.value === 'edit') {
    editContent.value = post.value?.content || ''
    editShow.value = true
    return
  }
  if (action.value === 'delete') onDelete()
}

async function onSave() {
  if (!editContent.value.trim()) {
    showToast('正文不能为空')
    return
  }
  saving.value = true
  try {
    await updatePost(post.value.postId, editContent.value.trim())
    post.value = { ...post.value, content: editContent.value.trim() }
    editShow.value = false
    showToast('已保存')
  } catch (e) {
    showToast(e.message)
  } finally {
    saving.value = false
  }
}

async function onDelete() {
  try {
    await showConfirmDialog({ title: '删除动态', message: '删除后别人就看不到了，评论和点赞也会一起消失。' })
  } catch (e) {
    return // 取消
  }
  try {
    await deletePost(post.value.postId)
    showToast('已删除')
    router.replace('/feed')
  } catch (e) {
    showToast(e.message)
  }
}

async function load() {
  loading.value = true
  error.value = null
  try {
    const detail = await getPost(route.params.id)
    post.value = detail?.post || null
    comments.value = Array.isArray(detail?.comments) ? detail.comments : []
    commentCursor.value = detail?.commentCursor || ''
    commentHasMore.value = Boolean(detail?.commentHasMore)
    loadFollowState()
  } catch (e) {
    error.value = e
  } finally {
    loading.value = false
  }
}

async function loadFollowState() {
  if (!showFollow.value) return
  try {
    const homepage = await getUserHomepage(post.value.userId)
    following.value = Boolean(homepage?.following)
  } catch (e) {
    // 主页接口失败不影响动态本身
  }
}

async function loadComments(reset = false) {
  if (!post.value?.postId) return
  if (commentsLoading.value) return
  commentsLoading.value = true
  commentsError.value = null
  try {
    const page = await listPostComments(post.value.postId, {
      cursor: reset ? undefined : commentCursor.value || undefined,
      size: 10
    })
    const rows = Array.isArray(page?.list) ? page.list : []
    comments.value = reset ? rows : comments.value.concat(rows)
    commentCursor.value = page?.nextCursor || ''
    commentHasMore.value = Boolean(page?.hasMore)
  } catch (e) {
    commentsError.value = e
  } finally {
    commentsLoading.value = false
  }
}

async function toggleLike() {
  if (!post.value) return
  try {
    const result = post.value.liked
      ? await unlikePost(post.value.postId)
      : await likePost(post.value.postId)
    post.value = {
      ...post.value,
      liked: Boolean(result?.liked ?? !post.value.liked),
      likeCount: Number(result?.likeCount ?? post.value.likeCount ?? 0)
    }
  } catch (e) {
    showToast(e.message || '点赞失败')
  }
}

async function toggleCollect() {
  if (!post.value) return
  try {
    const result = post.value.collected
      ? await uncollectPost(post.value.postId)
      : await collectPost(post.value.postId)
    post.value = {
      ...post.value,
      collected: Boolean(result?.collected ?? !post.value.collected),
      collectCount: Math.max(0, Number(post.value.collectCount || 0) + (post.value.collected ? -1 : 1))
    }
  } catch (e) {
    showToast(e.message || '收藏失败')
  }
}

async function toggleFollow() {
  if (!post.value || followLoading.value) return
  followLoading.value = true
  try {
    const result = following.value
      ? await unfollowUser(post.value.userId)
      : await followUser(post.value.userId)
    following.value = Boolean(result?.followed ?? !following.value)
    showToast(following.value ? '已关注' : '已取消关注')
  } catch (e) {
    showToast(e.message || '关注失败')
  } finally {
    followLoading.value = false
  }
}

function isReplying(item) {
  return Boolean(replyTarget.value) && String(replyTarget.value.commentId) === String(item.commentId)
}

function isMyComment(item) {
  return Boolean(item?.userId) && String(item.userId) === String(userStore.userId || '')
}

async function removeComment(item) {
  try {
    await showConfirmDialog({
      title: '删除评论',
      message: '删除后这条评论就看不到了，确定删除？',
      confirmButtonText: '删除',
      confirmButtonColor: '#ee0a24'
    })
  } catch (e) {
    return
  }
  try {
    await deletePostComment(post.value.postId, item.commentId)
    const removed = 1 + (Array.isArray(item.replies) ? item.replies.length : 0)
    post.value = {
      ...post.value,
      commentCount: Math.max(0, Number(post.value.commentCount || 0) - removed)
    }
    showToast('已删除')
    await loadComments(true)
  } catch (e) {
    showToast(e.message || '删除失败')
  }
}

function startReply(item) {
  replyTarget.value = item
}

function cancelReply() {
  replyTarget.value = null
}

async function sendComment() {
  const text = commentText.value.trim()
  if (!text) {
    showToast(replyTarget.value ? '先写点回复' : '先写点评论')
    return
  }
  commenting.value = true
  try {
    const result = await createPostComment(post.value.postId, text, replyTarget.value?.commentId)
    commentText.value = ''
    replyTarget.value = null
    if (Number(result?.auditStatus) === 1) {
      showToast('评论已发出')
      post.value.commentCount = Number(post.value.commentCount || 0) + 1
      await loadComments(true)
    } else {
      showToast('评论已提交，审核通过后展示')
    }
  } catch (e) {
    showToast(e.message || '评论失败')
  } finally {
    commenting.value = false
  }
}

function preview(index) {
  showImagePreview({ images: images.value, startPosition: index })
}

function openUser(userId) {
  if (userId) router.push(`/user/${userId}`)
}

onMounted(load)
</script>

<style scoped>
.post-detail {
  padding-bottom: 92px;
}

.post-detail__card {
  padding: 16px;
}

.post-detail__author {
  display: flex;
  align-items: center;
  gap: 10px;
}

.post-detail__who {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
  cursor: pointer;
}

.post-detail__who strong {
  font-size: 15px;
}

.post-detail__who span {
  color: var(--mida-text-weak);
  font-size: 11px;
}

.post-detail__content {
  margin: 14px 0 0;
  font-size: 15px;
  line-height: 1.75;
  white-space: pre-wrap;
  word-break: break-word;
}

.post-detail__images {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px;
  margin-top: 12px;
}

.post-detail__images--1 {
  grid-template-columns: minmax(0, 1fr);
}

.post-detail__images--3 {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.post-detail__image {
  width: 100%;
  aspect-ratio: 1 / 1;
  border-radius: 10px;
  overflow: hidden;
  background: #f2f3f5;
}

.post-detail__actions {
  display: flex;
  align-items: center;
  gap: 20px;
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid #f1f2f4;
}

.post-detail__actions button {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 0;
  border: none;
  background: transparent;
  color: #626a75;
  font-size: 13px;
  font-family: inherit;
  cursor: pointer;
}

.post-detail__actions button.is-on {
  color: var(--mida-primary-deep);
}

.post-detail__actions .muted {
  margin-left: auto;
}

.post-detail__actions .post-detail__report {
  padding: 4px 10px;
  border-radius: 999px;
  background: #fff7ed;
  color: #c2410c;
  font-size: 12px;
}

.post-detail__comments-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 10px;
}

.post-detail__comments-head strong {
  font-size: 15px;
}

.comment-list {
  display: flex;
  flex-direction: column;
}

.comment-item {
  display: flex;
  align-items: flex-start;
  gap: 9px;
  padding: 10px 0;
  border-bottom: 1px solid #f4f5f6;
}

.comment-item:last-child {
  border-bottom: none;
  padding-bottom: 0;
}

.comment-item.is-replying {
  margin: 0 -8px;
  padding-left: 8px;
  padding-right: 8px;
  border-radius: 10px;
  background: #fff7f2;
}

.comment-item__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 4px;
}

.comment-item__reply {
  margin-left: auto;
  padding: 0 2px;
  border: none;
  background: transparent;
  color: var(--mida-primary-deep);
  font-size: 11px;
  font-family: inherit;
  cursor: pointer;
}

.comment-item__delete {
  padding: 0 2px;
  border: none;
  background: transparent;
  color: #86909c;
  font-size: 11px;
  font-family: inherit;
  cursor: pointer;
}

.comment-item__delete:hover {
  color: #ee0a24;
}

.comment-replies {
  margin-left: 43px;
  padding-left: 10px;
  border-left: 2px solid #f2f3f5;
}

.comment-item--reply {
  padding: 8px 0;
  border-bottom: none;
}

.comment-item--reply:last-child {
  padding-bottom: 0;
}

.comment-item--reply .comment-item__head strong {
  font-size: 12px;
}

.comment-item__to {
  display: inline-block;
  margin-right: 4px;
  color: var(--mida-primary-deep);
  font-size: 12px;
}

.comment-item__body {
  flex: 1;
  min-width: 0;
}

.comment-item__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
}

.comment-item__head strong {
  font-size: 12.5px;
  color: #4e5969;
}

.comment-item__head span {
  flex: none;
  font-size: 10.5px;
  color: #a9afb8;
}

.comment-item__body p {
  margin: 4px 0 0;
  font-size: 13px;
  line-height: 1.6;
  word-break: break-word;
}

.comment-item__audit {
  display: inline-block;
  margin-top: 4px;
  font-size: 10px;
  color: #b76e00;
}

.post-detail__owner {
  margin-left: auto;
  padding: 4px 2px;
  font-size: 18px;
  color: var(--mida-text-weak);
}

.post-detail__edit {
  padding: 18px 16px 24px;
}

.post-detail__edit-title {
  margin-bottom: 10px;
  font-size: 16px;
  font-weight: 700;
}

.post-detail__more {
  margin-top: 12px;
}

.post-detail__bar {
  position: fixed;
  left: 50%;
  right: auto;
  transform: translateX(-50%);
  bottom: 0;
  z-index: 12;
  width: 100%;
  max-width: var(--mida-shell-width);
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 6px;
  padding: 9px 16px calc(9px + env(safe-area-inset-bottom));
  background: rgba(255, 255, 255, 0.96);
  border-top: 1px solid var(--mida-border);
}

.post-detail__bar-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.post-detail__reply-tip {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 4px 10px;
  border-radius: 8px;
  background: #fff7f2;
  color: var(--mida-primary-deep);
  font-size: 11px;
}

.post-detail__field {
  flex: 1;
  padding: 6px 12px;
  border-radius: 999px;
  background: #f4f5f7;
}

.post-detail__field :deep(.van-field__control) {
  font-size: 13px;
}
</style>
