<template>
  <div class="page post-publish">
    <van-nav-bar title="发动态" left-arrow fixed placeholder @click-left="router.back()" />

    <div class="section post-publish__intro">
      <h1>记录一件小事</h1>
      <p>发完会先进审核，审核通过后出现在搭子动态里。支持中文、英文和表情。</p>
    </div>

    <div class="section">
      <div class="card post-publish__editor">
        <van-field
          v-model="content"
          type="textarea"
          rows="6"
          maxlength="2000"
          show-word-limit
          autosize
          placeholder="今天想找谁一起？或者刚结束一场活动，想留句话……"
        />

        <div class="post-publish__images">
          <div class="post-publish__label">
            <span>图片</span>
            <span class="muted">选填，最多 3 张，单张 ≤5MB</span>
          </div>
          <van-uploader
            v-model="fileList"
            :max-count="3"
            :after-read="onUpload"
            :before-delete="onRemove"
            accept="image/*"
            multiple
          >
            <div class="post-publish__upload">
              <van-icon name="photograph" />
              <span>上传图片</span>
            </div>
          </van-uploader>
          <p class="muted post-publish__tip">图片上传到后端（jpg / png / gif / webp），点右上角 × 可以删掉。</p>
        </div>
      </div>
    </div>

    <div class="section">
      <div class="card post-publish__rules">
        <div class="post-publish__rule">
          <van-icon name="shield-o" />
          <div>
            <strong>审核说明</strong>
            <span>发布后由后端审核，状态为“审核中”时只有自己能在主页看到。</span>
          </div>
        </div>
        <div class="post-publish__rule">
          <van-icon name="friends-o" />
          <div>
            <strong>别放联系方式</strong>
            <span>手机号、微信号容易被审核拦下，用站内消息联系更稳。</span>
          </div>
        </div>
      </div>
    </div>

    <div class="bottom-bar">
      <van-button block round type="primary" :loading="submitting" @click="submit">
        发布动态
      </van-button>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import { createPost } from '@/api/social'
import { uploadImage } from '@/api/file'

const router = useRouter()
const content = ref('')
const submitting = ref(false)
const fileList = ref([])
const imageUrls = ref([])

const MAX_SIZE = 5 * 1024 * 1024

async function onUpload(item) {
  const files = Array.isArray(item) ? item : [item]
  for (const one of files) {
    if (one.file.size > MAX_SIZE) {
      one.status = 'failed'
      one.message = '超过 5MB'
      showToast('单张图片不能超过 5MB')
      continue
    }
    one.status = 'uploading'
    one.message = '上传中'
    try {
      const result = await uploadImage(one.file)
      one.status = 'done'
      one.message = ''
      if (result?.url) imageUrls.value.push(result.url)
    } catch (e) {
      one.status = 'failed'
      one.message = '上传失败'
      showToast(e.message || '图片上传失败')
    }
  }
}

function onRemove(file) {
  if (file?.url) imageUrls.value = imageUrls.value.filter((url) => url !== file.url)
  return true
}

async function submit() {
  const text = content.value.trim()
  if (!text) {
    showToast('先写点内容再发')
    return
  }
  if (text.length > 2000) {
    showToast('内容最多 2000 字')
    return
  }
  submitting.value = true
  try {
    const result = await createPost({ content: text, images: imageUrls.value })
    const passed = Number(result?.auditStatus) === 1
    showToast(passed ? '发布成功' : '已提交，审核通过后展示')
    router.replace(passed ? `/post/${result.postId}` : '/feed')
  } catch (e) {
    showToast(e.message || '发布失败')
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.post-publish {
  padding-bottom: 80px;
}

.post-publish__intro {
  padding-bottom: 0;
}

.post-publish__intro h1 {
  margin: 0;
  font-size: 20px;
  letter-spacing: 0.2px;
}

.post-publish__intro p {
  margin: 6px 0 0;
  font-size: 13px;
  line-height: 1.6;
  color: var(--mida-text-weak);
}

.post-publish__editor {
  padding: 4px 0;
}

.post-publish__editor :deep(.van-cell) {
  padding: 10px 16px;
}

.post-publish__editor :deep(.van-field__control) {
  font-size: 15px;
  line-height: 1.7;
}

.post-publish__images {
  margin: 4px 16px 12px;
  padding-top: 10px;
  border-top: 1px solid #f1f2f4;
}

.post-publish__label {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 4px;
  font-size: 13px;
  font-weight: 500;
}

.post-publish__label .muted {
  font-weight: 400;
}

.post-publish__images :deep(.van-cell) {
  padding-left: 0;
  padding-right: 0;
}

.post-publish__upload {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  width: 76px;
  height: 76px;
  border-radius: 10px;
  border: 1px dashed #e4e6ea;
  background: #fafbfc;
  color: var(--mida-text-weak);
  font-size: 12px;
}

.post-publish__upload .van-icon {
  font-size: 20px;
}

.post-publish__tip {
  margin: 8px 0 0;
  line-height: 1.5;
}

.post-publish__rules {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.post-publish__rule {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}

.post-publish__rule > .van-icon {
  flex: none;
  width: 30px;
  height: 30px;
  border-radius: 9px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: #fff4e8;
  color: #c25a1f;
  font-size: 17px;
}

.post-publish__rule strong {
  display: block;
  font-size: 13px;
}

.post-publish__rule span {
  display: block;
  margin-top: 2px;
  font-size: 12px;
  line-height: 1.55;
  color: var(--mida-text-weak);
}

.bottom-bar {
  position: fixed;
  left: 50%;
  right: auto;
  transform: translateX(-50%);
  bottom: 0;
  width: 100%;
  max-width: var(--mida-shell-width);
  z-index: 10;
}
</style>
