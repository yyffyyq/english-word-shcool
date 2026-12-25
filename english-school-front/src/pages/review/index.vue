<template>
  <view class="page">
    <AuthModals />
    <view class="header">
      <text class="title">复习</text>
      <text class="subtitle">按遗忘曲线巩固已学单词</text>
    </view>

    <view v-if="!isStudent" class="pending-panel">
      <text class="pending-text">复习由学生完成</text>
    </view>

    <template v-else>
      <view class="card" @tap="handleStart">
        <text class="card-num">{{ pendingCount }}</text>
        <text class="card-label">待复习</text>
        <text v-if="loading" class="card-tip">加载中...</text>
        <text v-else-if="totalCount > 0" class="card-tip">
          已完成 {{ finishedCount }} / {{ totalCount }}
        </text>
        <text v-else class="card-tip">今天没有复习任务</text>
      </view>

      <view
        class="start-btn"
        :class="{ disabled: loading || pendingCount <= 0 }"
        @tap="handleStart"
      >
        <text class="btn-text">{{ startBtnText }}</text>
      </view>
    </template>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { getTodayReview } from '@/api/xueshengfuxi'
import AuthModals from '@/components/AuthModals.vue'
import { useAuth } from '@/composables/useAuth'
import { useUserStore } from '@/store/user'
import {
  getReviewFinishedCount,
  getReviewListCache,
  getReviewPendingWords,
  mergeTodayReview,
  type ReviewWordItem,
} from '@/utils/reviewCache'

const auth = useAuth()
const store = useUserStore()

const loading = ref(false)
const words = ref<ReviewWordItem[]>([])
const isStudent = computed(() => store.isStudent.value)

const totalCount = computed(() => words.value.length)
const pendingCount = computed(() => getReviewPendingWords(words.value).length)
const finishedCount = computed(() => getReviewFinishedCount(words.value))
const startBtnText = computed(() => {
  if (loading.value) return '加载中...'
  if (totalCount.value === 0) return '暂无复习'
  if (pendingCount.value <= 0) return '今日已完成'
  return '开始复习'
})

onShow(() => {
  loadTodayReview()
})

async function loadTodayReview() {
  if (!isStudent.value) {
    words.value = []
    return
  }

  const cache = getReviewListCache()
  if (cache) {
    words.value = cache.words || []
  }

  if (!auth.guardPageAccess({ silent: true })) {
    if (!cache) words.value = []
    return
  }

  loading.value = true
  try {
    const response = await getTodayReview()
    const result = response.data
    if (result.code !== 0 || !result.data) {
      throw new Error(result.message || '获取今日复习失败')
    }
    words.value = mergeTodayReview(result.data).words
  } catch (error) {
    if (!cache) words.value = []
    const message = error instanceof Error ? error.message : '获取今日复习失败'
    uni.showToast({ title: message, icon: 'none' })
  } finally {
    loading.value = false
  }
}

function handleStart() {
  if (!auth.guardPageAccess()) return
  if (loading.value) return
  if (pendingCount.value <= 0) {
    uni.showToast({
      title: totalCount.value > 0 ? '今日复习已完成' : '暂无待复习单词',
      icon: 'none',
    })
    return
  }
  uni.navigateTo({ url: '/pages/review/learn' })
}
</script>

<style scoped lang="scss">
.page {
  min-height: 100vh;
  padding: 32rpx;
  background: #f3f8fd;
}

.header {
  margin-bottom: 40rpx;
}

.title {
  display: block;
  font-size: 44rpx;
  font-weight: 700;
  color: #1f2a37;
}

.subtitle {
  display: block;
  margin-top: 8rpx;
  font-size: 26rpx;
  color: #7a8594;
}

.card {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 280rpx;
  margin-bottom: 40rpx;
  border-radius: 32rpx;
  background: #fff;
  box-shadow: 0 10rpx 28rpx rgba(75, 168, 245, 0.12);
  border: 2rpx solid #e8f4fe;
}

.card-num {
  font-size: 72rpx;
  font-weight: 700;
  color: #ff8a3d;
}

.card-label {
  margin-top: 8rpx;
  font-size: 26rpx;
  color: #7a8594;
}

.card-tip {
  margin-top: 16rpx;
  font-size: 22rpx;
  color: #a8b0bc;
}

.start-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 96rpx;
  border-radius: 48rpx;
  background: linear-gradient(135deg, #ff8a3d 0%, #ffb074 100%);
  box-shadow: 0 10rpx 24rpx rgba(255, 138, 61, 0.3);

  &.disabled {
    opacity: 0.45;
    box-shadow: none;
  }
}

.btn-text {
  font-size: 30rpx;
  font-weight: 600;
  color: #fff;
  letter-spacing: 4rpx;
}

.pending-panel {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 320rpx;
  border-radius: 32rpx;
  background: #fff;
  border: 2rpx solid #e8f4fe;
}

.pending-text {
  font-size: 30rpx;
  color: #7a8594;
}
</style>
