<template>
  <div class="page--no-tab">
    <van-nav-bar title="发动态" left-arrow fixed placeholder @click-left="$router.back()" />

    <div class="publish-wrap">
      <van-field
        v-model="content"
        type="textarea"
        rows="5"
        maxlength="2000"
        show-word-limit
        placeholder="分享此刻的想法…"
        autosize
      />

      <div class="publish-imgs">
        <van-uploader
          v-model="fileList"
          :max-count="9"
          :after-read="afterRead"
          multiple
        />
        <van-button
          size="small"
          icon="photograph"
          plain
          type="primary"
          :loading="shooting"
          class="publish-camera"
          @click="onCapture"
        >
          拍照
        </van-button>
      </div>

      <van-button
        type="primary"
        block
        round
        :loading="submitting"
        class="publish-btn"
        @click="onSubmit"
      >
        发布
      </van-button>
      <div class="publish-tip">发布后进入审核，通过前仅自己可见</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast, showSuccessToast, type UploaderFileListItem } from 'vant'
import { publishPost } from '@/api/modules/content'
import { uploadImage } from '@/api/modules/file'
import { Bridge } from '@/bridge'
import { createIdempotency } from '@/utils/idempotency'
import { dataUrlToFile } from '@/utils/file'
import { ApiError, toastError } from '@/utils/error'

const router = useRouter()
const content = ref('')
const fileList = ref<UploaderFileListItem[]>([])
const submitting = ref(false)
const shooting = ref(false)

/** 一次发帖一个幂等键：失败重试沿用，成功后重置，避免第二篇被判重复 */
const idem = createIdempotency()

function afterRead(items: UploaderFileListItem | UploaderFileListItem[]) {
  const arr = Array.isArray(items) ? items : [items]
  arr.forEach((it) => {
    if (it.file) {
      it.url = URL.createObjectURL(it.file)
      it.status = 'done'
    }
  })
}

/** 拍照：壳内走 @capacitor/camera，H5 降级 <input type=file>；统一 10s 超时 */
async function onCapture() {
  shooting.value = true
  try {
    const res = await Bridge.captureImage()
    const dataUrl = res.data?.dataUrl
    if (res.code !== 0 || !dataUrl) {
      if (res.code !== 0) showToast(res.message || '拍照失败')
      return
    }
    const file = dataUrlToFile(dataUrl, `camera-${Date.now()}.jpg`)
    if (!file) {
      showToast('图片解析失败，请重试')
      return
    }
    fileList.value.push({ file, url: dataUrl, status: 'done', isImage: true })
  } finally {
    shooting.value = false
  }
}

async function onSubmit() {
  const text = content.value.trim()
  if (!text && fileList.value.length === 0) {
    showToast('写点什么或加张图吧')
    return
  }
  submitting.value = true
  try {
    // 图片先传 /api/v1/files/upload 拿公开 url，再发帖
    const images: string[] = []
    for (let i = 0; i < fileList.value.length; i++) {
      const it = fileList.value[i]
      if (!it.file) continue
      try {
        images.push(await uploadImage(it.file))
      } catch {
        // 上传失败单独提示序号，便于用户删掉重选（不再走下面的通用错误分支）
        showToast(`第 ${i + 1} 张图片上传失败，请重试`)
        return
      }
    }
    await publishPost({ content: text, images }, idem())
    idem.reset()
    showSuccessToast('发布成功，审核中')
    router.replace('/feed')
  } catch (e) {
    if (e instanceof ApiError && e.code === 4001) {
      showToast('内容命中审核规则，请修改后重试')
    } else if (e instanceof ApiError && e.isAuthInsufficient) {
      showToast('发动态需完成实名认证（L2）')
    } else if (e instanceof ApiError && e.isDuplicate) {
      showSuccessToast('已发布过，请勿重复提交')
    } else {
      toastError(e)
    }
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.publish-wrap {
  padding: 12px;
}
.publish-imgs {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 8px 0;
}
.publish-camera {
  flex-shrink: 0;
}
.publish-btn {
  margin-top: 20px;
}
.publish-tip {
  margin-top: 12px;
  font-size: 12px;
  color: var(--mida-text-secondary);
  text-align: center;
}
</style>
