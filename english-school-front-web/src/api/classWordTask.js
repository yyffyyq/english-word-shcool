import request from '@/utils/request'

// 班级词书任务分页查询
export function listClassWordTaskByPage(data) {
  return request({
    url: '/classWordTask/list/page/vo',
    method: 'post',
    headers: { repeatSubmit: false },
    data
  })
}

// 班级绑定词书
export function bindClassWordTask(data) {
  return request({
    url: '/classWordTask/bind',
    method: 'post',
    headers: { repeatSubmit: false },
    data
  })
}

// 解除班级词书绑定（状态改为 STOPPED）
export function unbindClassWordTask(id) {
  return request({
    url: '/classWordTask/' + id,
    method: 'delete'
  })
}
