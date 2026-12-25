import request from '@/utils/request'

// 管理员手动生成复习计划
export function runReviewPlan(data) {
  return request({
    url: '/studentReview/plan/run',
    method: 'post',
    headers: { repeatSubmit: false },
    data
  })
}
