import { getStorage, removeStorage, setStorage } from '@/utils/storage'

const REVIEW_CACHE_KEY = 'english_school_today_review'

export type ReviewWordItem = API.StudentReviewWordVO & {
  reviewed?: boolean
}

export type ReviewListCache = {
  studentId?: number
  classId?: number
  wordCount?: number
  reviewDate: string
  words: ReviewWordItem[]
}

export function formatReviewDate(date = new Date()) {
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

export function getReviewListCache(): ReviewListCache | null {
  const cache = getStorage<ReviewListCache>(REVIEW_CACHE_KEY)
  if (!cache || cache.reviewDate !== formatReviewDate()) {
    if (cache) removeStorage(REVIEW_CACHE_KEY)
    return null
  }
  return cache
}

export function mergeTodayReview(data: API.StudentReviewCacheVO) {
  const previous = getReviewListCache()
  const remoteWords = data.words || []
  const remoteIds = new Set(
    remoteWords.map((word) => word.wordId).filter((id): id is number => id != null),
  )
  const finished = (previous?.words || []).filter(
    (word) => word.reviewed && word.wordId != null && !remoteIds.has(word.wordId),
  )
  const words: ReviewWordItem[] = [
    ...remoteWords.map((word) => ({ ...word, reviewed: false })),
    ...finished,
  ]
  const cache: ReviewListCache = {
    studentId: data.studentId,
    classId: data.classId,
    wordCount: words.length,
    reviewDate: formatReviewDate(),
    words,
  }
  setStorage(REVIEW_CACHE_KEY, cache)
  return cache
}

export function markReviewWordAnswered(wordId: number, progressStatus?: string) {
  const cache = getReviewListCache()
  if (!cache) return null

  const words = cache.words.map((word) => {
    if (word.wordId !== wordId) return word
    return {
      ...word,
      reviewed: true,
      progressStatus: progressStatus || word.progressStatus,
    }
  })
  const next: ReviewListCache = {
    ...cache,
    words,
    wordCount: words.length,
  }
  setStorage(REVIEW_CACHE_KEY, next)
  return next
}

export function getReviewPendingWords(words: ReviewWordItem[] = []) {
  return words.filter((word) => !word.reviewed)
}

export function getReviewFinishedCount(words: ReviewWordItem[] = []) {
  return words.filter((word) => word.reviewed).length
}

export function getReviewReasonLabel(reason?: string) {
  const value = (reason || '').toUpperCase()
  if (value === 'DAY1_FOLLOWUP') return '昨天新学'
  if (value === 'WRONG_RETRY') return '答错重来'
  if (value === 'HIGH_WRONG') return '高频错题'
  if (value === 'CURVE') return '曲线到期'
  return ''
}

export function isReviewMastered(status?: string) {
  return (status || '').toUpperCase() === 'MASTERED'
}
