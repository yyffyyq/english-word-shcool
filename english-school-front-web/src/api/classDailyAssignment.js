import request from '@/utils/request'

// 手动触发每日单词分配
export function runDailyAssignment(data) {
  return request({
    url: '/classDailyAssignment/run',
    method: 'post',
    headers: { repeatSubmit: false },
    data
  })
}

// 按周次单元追加今日学习计划
export function assignUnitPlan(data) {
  return request({
    url: '/classDailyAssignment/unit',
    method: 'post',
    headers: { repeatSubmit: false },
    data
  })
}

// 查询班级今日学习单词
export function getClassTodayPlan(classId) {
  return request({
    url: '/classDailyAssignment/class/' + classId + '/today',
    method: 'get'
  })
}
