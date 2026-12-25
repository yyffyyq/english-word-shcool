<template>
  <view class="page">
    <AuthModals />

    <view class="progress-bar">
      <text class="progress-text">已完成 {{ finishedCount }} / {{ totalCount }}</text>
    </view>

    <view v-if="phase === 'finished'" class="finished-card">
      <text class="finished-icon">✓</text>
      <text class="finished-title">今日复习完成</text>
      <text class="finished-desc">已完成今天的 {{ totalCount }} 个复习词</text>
      <view class="action-btn" @tap="handleComplete">
        <text class="action-btn-text">完成</text>
      </view>
    </view>

    <view v-else-if="currentWord" class="stage">
      <view class="word-panel">
        <text v-if="reasonLabel" class="reason-tag">{{ reasonLabel }}</text>
        <view class="word-row">
          <text class="word-text">{{ currentWord.wordText }}</text>
          <text v-if="choiceResult === true" class="result-icon correct">✓</text>
        </view>
        <text class="phonetic">{{ currentWord.phonetic || '' }}</text>
      </view>

      <view class="options">
        <view
          v-for="option in currentOptions"
          :key="option.id"
          class="option-card"
          :class="getOptionClass(option)"
          @tap="handleSelectOption(option)"
        >
          <text class="option-text">{{ option.optionText }}</text>
        </view>
      </view>

      <view v-if="choiceResult === false" class="correct-tip">
        <text class="correct-tip-label">正确答案</text>
        <text class="correct-tip-value">{{ choiceCorrectAnswer }}</text>
      </view>
      <view v-else-if="masteredNow" class="correct-tip mastered-tip">
        <text class="correct-tip-value">这个词已掌握</text>
      </view>

      <view
        v-if="choiceResult !== null"
        class="action-btn"
        :class="{ disabled: submitting }"
        @tap="handleNext"
      >
        <text class="action-btn-text">下一词</text>
      </view>
    </view>

    <view v-else class="empty-wrap">
      <text class="empty-text">{{ emptyText }}</text>
      <view class="action-btn ghost" @tap="handleComplete">
        <text class="action-btn-text ghost-text">返回</text>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { answerChoice1 } from '@/api/xueshengfuxi'
import AuthModals from '@/components/AuthModals.vue'
import { useAuth } from '@/composables/useAuth'
import {
  getReviewFinishedCount,
  getReviewListCache,
  getReviewPendingWords,
  getReviewReasonLabel,
  isReviewMastered,
  markReviewWordAnswered,
  type ReviewWordItem,
} from '@/utils/reviewCache'

const auth = useAuth()

const words = ref<ReviewWordItem[]>([])
const queue = ref<ReviewWordItem[]>([])
const queueIndex = ref(0)
const phase = ref<'choice' | 'finished'>('choice')
const submitting = ref(false)
const emptyText = ref('暂无待复习单词')
const selectedOptionId = ref<number | null>(null)
const choiceResult = ref<boolean | null>(null)
const choiceCorrectAnswer = ref('')
const masteredNow = ref(false)

const currentWord = computed(() => queue.value[queueIndex.value] || null)
const currentOptions = computed(() => currentWord.value?.options || [])
const totalCount = computed(() => words.value.length)
const finishedCount = computed(() => getReviewFinishedCount(words.value))
const reasonLabel = computed(() => getReviewReasonLabel(currentWord.value?.reason))

onLoad(() => {
  initReviewSession()
})

function initReviewSession() {
  if (!auth.guardPageAccess({ silent: true })) {
    emptyText.value = '请先登录'
    return
  }

  const cache = getReviewListCache()
  if (!cache?.words?.length) {
    emptyText.value = '复习数据已过期，请返回重新进入'
    return
  }

  words.value = [...cache.words]
  queue.value = getReviewPendingWords(words.value)
  queueIndex.value = 0
  if (queue.value.length === 0) {
    phase.value = words.value.length > 0 ? 'finished' : 'choice'
    if (words.value.length === 0) emptyText.value = '暂无待复习单词'
    return
  }
  resetChoice()
}

function resetChoice() {
  selectedOptionId.value = null
  choiceResult.value = null
  choiceCorrectAnswer.value = ''
  masteredNow.value = false
  phase.value = 'choice'
}

function getOptionClass(option: API.StudentStudyOptionVO) {
  if (choiceResult.value === null || selectedOptionId.value === null) return ''
  if (option.id === selectedOptionId.value) {
    return choiceResult.value ? 'option-correct' : 'option-wrong'
  }
  return 'option-disabled'
}

async function handleSelectOption(option: API.StudentStudyOptionVO) {
  if (choiceResult.value !== null || submitting.value) return
  if (!currentWord.value?.wordId || !option.id) return

  submitting.value = true
  selectedOptionId.value = option.id
  try {
    const response = await answerChoice1({
      wordId: currentWord.value.wordId,
      optionId: option.id,
    })
    const result = response.data
    if (result.code !== 0 || !result.data) {
      throw new Error(result.message || '判题失败')
    }

    choiceResult.value = Boolean(result.data.correct)
    choiceCorrectAnswer.value =
      result.data.correctAnswer || currentWord.value.correctMeaning || ''
    masteredNow.value = isReviewMastered(result.data.progressStatus)
    const saved = markReviewWordAnswered(
      currentWord.value.wordId,
      result.data.progressStatus,
    )
    if (saved) words.value = [...saved.words]
  } catch (error) {
    selectedOptionId.value = null
    const message = error instanceof Error ? error.message : '判题失败'
    uni.showToast({ title: message, icon: 'none' })
  } finally {
    submitting.value = false
  }
}

function handleNext() {
  if (choiceResult.value === null || submitting.value) return
  const nextIndex = queueIndex.value + 1
  if (nextIndex < queue.value.length) {
    queueIndex.value = nextIndex
    resetChoice()
    return
  }
  phase.value = 'finished'
}

function handleComplete() {
  uni.navigateBack({
    fail: () => {
      uni.redirectTo({ url: '/pages/review/index' })
    },
  })
}
</script>

<style scoped lang="scss">
.page {
  min-height: 100vh;
  padding: 32rpx;
  padding-bottom: 80rpx;
  background: #f3f8fd;
  box-sizing: border-box;
}

.progress-bar {
  display: flex;
  justify-content: center;
  margin-bottom: 32rpx;
}

.progress-text {
  font-size: 28rpx;
  font-weight: 600;
  color: #ff8a3d;
  letter-spacing: 2rpx;
}

.stage {
  display: flex;
  flex-direction: column;
}

.word-panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 220rpx;
  padding: 40rpx 32rpx;
  margin-bottom: 32rpx;
  border-radius: 32rpx;
  background: #fff;
  box-shadow: 0 10rpx 28rpx rgba(75, 168, 245, 0.12);
  border: 2rpx solid #e8f4fe;
}

.reason-tag {
  margin-bottom: 16rpx;
  padding: 4rpx 16rpx;
  border-radius: 999rpx;
  font-size: 22rpx;
  color: #ff8a3d;
  background: rgba(255, 138, 61, 0.12);
}

.word-row {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 16rpx;
}

.word-text {
  font-size: 56rpx;
  font-weight: 600;
  color: #1a1a1a;
  line-height: 1.3;
}

.phonetic {
  margin-top: 12rpx;
  font-size: 28rpx;
  color: #8e8e93;
}

.result-icon {
  font-size: 40rpx;
  font-weight: 600;
  line-height: 1;

  &.correct {
    color: #34c759;
  }
}

.options {
  display: flex;
  flex-direction: column;
  gap: 20rpx;
  margin-bottom: 24rpx;
}

.option-card {
  display: flex;
  align-items: center;
  min-height: 96rpx;
  padding: 28rpx 32rpx;
  border-radius: 24rpx;
  background: #fff;
  box-shadow: 0 6rpx 18rpx rgba(75, 168, 245, 0.08);
  border: 2rpx solid #e8f4fe;
  box-sizing: border-box;

  &.option-correct {
    background: #eaf7ef;
    border-color: #34c759;
  }

  &.option-wrong {
    background: #fdeeee;
    border-color: #ff9f9a;
  }

  &.option-disabled {
    opacity: 0.55;
  }
}

.option-text {
  font-size: 30rpx;
  color: #1a1a1a;
  line-height: 1.4;
}

.correct-tip {
  display: flex;
  flex-direction: column;
  gap: 8rpx;
  padding: 24rpx 28rpx;
  margin-bottom: 24rpx;
  border-radius: 16rpx;
  background: rgba(255, 122, 48, 0.08);
}

.mastered-tip {
  background: rgba(52, 199, 89, 0.12);
}

.correct-tip-label {
  font-size: 22rpx;
  color: #8e8e93;
}

.correct-tip-value {
  font-size: 30rpx;
  font-weight: 500;
  color: #1a1a1a;
}

.action-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 96rpx;
  margin-top: 16rpx;
  border-radius: 48rpx;
  background: linear-gradient(135deg, #ff8a3d 0%, #ffb074 100%);
  box-shadow: 0 10rpx 24rpx rgba(255, 138, 61, 0.28);
  box-sizing: border-box;

  &.disabled {
    opacity: 0.45;
    box-shadow: none;
  }

  &.ghost {
    background: transparent;
    border: 2rpx solid #ff8a3d;
    box-shadow: none;
  }
}

.action-btn-text {
  font-size: 30rpx;
  font-weight: 600;
  color: #fff;
  letter-spacing: 4rpx;

  &.ghost-text {
    color: #ff8a3d;
  }
}

.finished-card,
.empty-wrap {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 80rpx 40rpx;
  border-radius: 32rpx;
  background: #fff;
  box-shadow: 0 10rpx 28rpx rgba(75, 168, 245, 0.12);
  border: 2rpx solid #e8f4fe;

  .action-btn {
    width: 100%;
    align-self: stretch;
    margin-top: 8rpx;
  }
}

.finished-icon {
  font-size: 72rpx;
  color: #34c759;
  line-height: 1;
}

.finished-title {
  margin-top: 24rpx;
  font-size: 36rpx;
  font-weight: 600;
  color: #1a1a1a;
}

.finished-desc,
.empty-text {
  margin-top: 12rpx;
  margin-bottom: 40rpx;
  font-size: 26rpx;
  color: #8e8e93;
  text-align: center;
}
</style>
