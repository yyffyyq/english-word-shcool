import request from '@/utils/request'

// 班级分页查询
export function listClassByPage(data) {
  return request({
    url: '/classInfo/list/page/vo',
    method: 'post',
    headers: { repeatSubmit: false },
    data
  })
}

// 班级详情
export function getClassInfo(id) {
  return request({
    url: '/classInfo/' + id,
    method: 'get'
  })
}

// 班级学生列表
export function listClassStudents(id) {
  return request({
    url: '/classInfo/' + id + '/students',
    method: 'get'
  })
}

// 刷新班级邀请码
export function refreshClassInvite(id) {
  return request({
    url: '/classInfo/' + id + '/refresh-invite',
    method: 'post'
  })
}
