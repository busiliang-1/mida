<template>
  <div class="page--no-tab">
    <van-nav-bar title="挂售闲置" left-arrow fixed placeholder @click-left="$router.back()" />

    <!-- 资料加载中：避免「先闪一下未认证」 -->
    <div v-if="checking" class="guard mida-card">
      <van-loading vertical>正在校验认证等级…</van-loading>
    </div>

    <!-- L3 门槛：未认证展示引导，不硬报错 -->
    <div v-else-if="!isL3" class="guard mida-card">
      <van-empty image="error" description="挂售闲置需要 L3 学校认证" />
      <div class="guard__tip">完成学校认证后即可挂售，请前往「我的 - 认证中心」。</div>
      <van-button type="primary" block round @click="$router.back()">返回</van-button>
    </div>

    <div v-else class="publish-wrap">
      <van-cell-group inset>
        <van-field v-model="form.title" label="标题" maxlength="60" placeholder="例如：九成新自行车" />
        <van-field v-model="form.price" label="价格" type="number" placeholder="0.00" />
        <van-field
          v-model="form.description"
          label="描述"
          type="textarea"
          rows="3"
          maxlength="1000"
          autosize
          placeholder="补充成色、入手渠道等"
        />
      </van-cell-group>

      <div class="category-block">
        <div class="mida-section-title">分类</div>
        <van-radio-group v-model="form.category" direction="horizontal" class="category-group">
          <van-radio v-for="c in categories" :key="c" :name="c">{{ c }}</van-radio>
        </van-radio-group>
      </div>

      <div class="category-block">
        <div class="mida-section-title">图片（必填）</div>
        <div class="publish-imgs">
          <van-uploader v-model="fileList" :max-count="9" :after-read="afterRead" multiple />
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
      </div>

      <van-button
        type="primary"
        block
        round
        :loading="submitting"
        class="submit-btn"
        @click="onSubmit"
      >
        发布
      </van-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { showToast, showSuccessToast, type UploaderFileListItem } from 'vant'
import { publishGoods } from '@/api/modules/goods'
import { uploadImage } from '@/api/modules/file'
import { Bridge } from '@/bridge'
import { useUserStore } from '@/stores/user'
import { createIdempotency } from '@/utils/idempotency'
import { dataUrlToFile } from '@/utils/file'
import { ApiError, toastError } from '@/utils/error'

const router = useRouter()
const userStore = useUserStore()

const categories = ['书籍', '数码', '衣物', '其他']
const form = ref({
  title: '',
  category: '书籍',
  price: '',
  description: '',
})
const fileList = ref<UploaderFileListItem[]>([])
const submitting = ref(false)
const checking = ref(true)
const shooting = ref(false)

/** 一次挂售一个幂等键：失败重试沿用，成功后重置 */
const idem = createIdempotency()

const isL3 = computed(() => userStore.isL3())

onMounted(async () => {
  // 直接进入本页（冷启动 / 刷新）时 profile 可能还没加载，先预热再判等级
  await userStore.ensureProfile()
  checking.value = false
})

function afterRead(items: UploaderFileListItem | UploaderFileListItem[]) {
  const arr = Array.isArray(items) ? items : [items]
  arr.forEach((it) => {
    if (it.file) {
      it.url = URL.createObjectURL(it.file)
      it.status = 'done'
    }
  })
}

/** 拍照：壳内走 @capacitor/camera，H5 降级 <input type=file> */
async function onCapture() {
  shooting.value = true
  try {
    const res = await Bridge.captureImage()
    const dataUrl = res.data?.dataUrl
    if (res.code !== 0 || !dataUrl) {
      if (res.code !== 0) showToast(res.message || '拍照失败')
      return
    }
    const file = dataUrlToFile(dataUrl, `goods-${Date.now()}.jpg`)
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
  if (!form.value.title.trim()) return showToast('请填写标题')
  if (!form.value.price || Number(form.value.price) <= 0) return showToast('请填写有效价格')
  if (fileList.value.length === 0) return showToast('请至少上传一张图片')
  submitting.value = true
  try {
    const images: string[] = []
    for (let i = 0; i < fileList.value.length; i++) {
      const it = fileList.value[i]
      if (!it.file) continue
      try {
        images.push(await uploadImage(it.file))
      } catch {
        showToast(`第 ${i + 1} 张图片上传失败，请重试`)
        return
      }
    }
    const res = await publishGoods({ ...form.value, images }, idem())
    idem.reset()
    showSuccessToast('挂售成功')
    router.replace('/goods')
  } catch (e) {
    if (e instanceof ApiError && e.isAuthInsufficient) {
      showToast('需要 L3 学校认证才能挂售')
    } else if (e instanceof ApiError && e.code === 4001) {
      showToast('内容命中审核规则，请修改后重试')
    } else if (e instanceof ApiError && e.isDuplicate) {
      showSuccessToast('已提交过，请勿重复挂售')
    } else {
      toastError(e)
    }
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.guard {
  margin: 16px;
  padding: 16px;
}
.guard__tip {
  font-size: 13px;
  color: var(--mida-text-secondary);
  text-align: center;
  margin: 8px 0 16px;
}
.publish-wrap {
  padding: 12px;
}
.publish-imgs {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 0 8px;
}
.publish-camera {
  flex-shrink: 0;
}
.category-block {
  margin-top: 16px;
}
.category-group {
  padding: 0 8px;
}
.submit-btn {
  margin-top: 20px;
}
</style>
