<template>
  <div class="app-container">
    <el-form :model="queryParams" ref="queryRef" :inline="true" v-show="showSearch" label-width="80px">
      <el-form-item label="班级名称" prop="className">
        <el-input v-model="queryParams.className" placeholder="请输入班级名称" clearable style="width: 180px" @keyup.enter="handleQuery" />
      </el-form-item>
      <el-form-item label="年级" prop="grade">
        <el-input v-model="queryParams.grade" placeholder="请输入年级" clearable style="width: 140px" @keyup.enter="handleQuery" />
      </el-form-item>
      <el-form-item label="学校" prop="schoolName">
        <el-input v-model="queryParams.schoolName" placeholder="请输入学校" clearable style="width: 180px" @keyup.enter="handleQuery" />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="班级状态" clearable style="width: 140px">
          <el-option label="启用" value="ACTIVE" />
          <el-option label="停用" value="DISABLED" />
        </el-select>
      </el-form-item>
      <el-form-item label="教师ID" prop="teacherId">
        <el-input v-model="queryParams.teacherId" placeholder="教师用户ID" clearable style="width: 140px" @keyup.enter="handleQuery" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button icon="Refresh" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb8">
      <right-toolbar v-model:showSearch="showSearch" @queryTable="getList"></right-toolbar>
    </el-row>

    <el-table v-loading="loading" :data="classList">
      <el-table-column label="ID" align="center" prop="id" width="80" />
      <el-table-column label="班级名称" align="center" prop="className" min-width="140" :show-overflow-tooltip="true" />
      <el-table-column label="年级" align="center" prop="grade" width="100" />
      <el-table-column label="学校" align="center" prop="schoolName" min-width="160" :show-overflow-tooltip="true" />
      <el-table-column label="教师ID" align="center" prop="teacherId" width="100" />
      <el-table-column label="邀请码" align="center" prop="inviteCode" width="120">
        <template #default="scope">
          <span>{{ scope.row.inviteCode || '-' }}</span>
          <el-button v-if="scope.row.inviteCode" link type="primary" @click="copyInvite(scope.row.inviteCode)">复制</el-button>
        </template>
      </el-table-column>
      <el-table-column label="学生数" align="center" prop="studentCount" width="90" />
      <el-table-column label="状态" align="center" prop="status" width="100">
        <template #default="scope">
          <el-tag v-if="scope.row.status === 'ACTIVE'" type="success">启用</el-tag>
          <el-tag v-else-if="scope.row.status === 'DISABLED'" type="info">停用</el-tag>
          <el-tag v-else>{{ scope.row.status || '-' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" align="center" prop="createdAt" width="170">
        <template #default="scope"><span>{{ parseTime(scope.row.createdAt) }}</span></template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="260" class-name="small-padding fixed-width">
        <template #default="scope">
          <el-button link type="primary" icon="View" @click="handleDetail(scope.row)">详情</el-button>
          <el-button link type="primary" icon="User" @click="handleStudents(scope.row)">学生</el-button>
          <el-button link type="primary" icon="Refresh" @click="handleRefreshInvite(scope.row)">刷新邀请码</el-button>
        </template>
      </el-table-column>
    </el-table>

    <pagination
      v-show="total > 0"
      :total="total"
      v-model:page="queryParams.pageNum"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
    />

    <el-dialog title="班级详情" v-model="detailOpen" width="640px" append-to-body>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="班级ID">{{ detail.id || '-' }}</el-descriptions-item>
        <el-descriptions-item label="教师ID">{{ detail.teacherId || '-' }}</el-descriptions-item>
        <el-descriptions-item label="班级名称">{{ detail.className || '-' }}</el-descriptions-item>
        <el-descriptions-item label="年级">{{ detail.grade || '-' }}</el-descriptions-item>
        <el-descriptions-item label="学校" :span="2">{{ detail.schoolName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="邀请码">{{ detail.inviteCode || '-' }}</el-descriptions-item>
        <el-descriptions-item label="在班学生">{{ detail.studentCount ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ statusLabel(detail.status) }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ parseTime(detail.createdAt) || '-' }}</el-descriptions-item>
        <el-descriptions-item label="更新时间" :span="2">{{ parseTime(detail.updatedAt) || '-' }}</el-descriptions-item>
      </el-descriptions>
    </el-dialog>

    <el-dialog :title="studentTitle" v-model="studentOpen" width="760px" append-to-body>
      <el-table v-loading="studentLoading" :data="studentList">
        <el-table-column label="学生ID" align="center" prop="studentId" width="90" />
        <el-table-column label="姓名" align="center" prop="realName" min-width="120" />
        <el-table-column label="学号" align="center" prop="studentNo" min-width="120">
          <template #default="scope"><span>{{ scope.row.studentNo || '-' }}</span></template>
        </el-table-column>
        <el-table-column label="状态" align="center" prop="status" width="100">
          <template #default="scope"><span>{{ scope.row.status || '-' }}</span></template>
        </el-table-column>
        <el-table-column label="加入时间" align="center" prop="joinedAt" width="170">
          <template #default="scope"><span>{{ parseTime(scope.row.joinedAt) || '-' }}</span></template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!studentLoading && studentList.length === 0" description="当前没有在班学生" />
    </el-dialog>
  </div>
</template>

<script setup name="ClassInfo">
import { listClassByPage, getClassInfo, listClassStudents, refreshClassInvite } from '@/api/classInfo'

const { proxy } = getCurrentInstance()

const classList = ref([])
const loading = ref(false)
const showSearch = ref(true)
const total = ref(0)
const detailOpen = ref(false)
const detail = ref({})
const studentOpen = ref(false)
const studentLoading = ref(false)
const studentList = ref([])
const studentTitle = ref('在班学生')

const queryParams = ref({
  pageNum: 1,
  pageSize: 10,
  className: undefined,
  grade: undefined,
  schoolName: undefined,
  status: undefined,
  teacherId: undefined,
  sortField: 'createdAt',
  sortOrder: 'descend'
})

function statusLabel(status) {
  if (status === 'ACTIVE') return '启用'
  if (status === 'DISABLED') return '停用'
  return status || '-'
}

function buildQuery() {
  const query = { ...queryParams.value }
  ;['className', 'grade', 'schoolName', 'status'].forEach(key => {
    if (query[key] === '') query[key] = undefined
  })
  if (query.teacherId === '' || query.teacherId === undefined || query.teacherId === null) {
    query.teacherId = undefined
  } else {
    query.teacherId = Number(query.teacherId)
  }
  return query
}

function getList() {
  loading.value = true
  listClassByPage(buildQuery()).then(res => {
    const page = res.data || {}
    classList.value = page.records || []
    total.value = Number(page.totalRow || 0)
  }).finally(() => {
    loading.value = false
  })
}

function handleQuery() {
  queryParams.value.pageNum = 1
  getList()
}

function resetQuery() {
  proxy.resetForm('queryRef')
  handleQuery()
}

function handleDetail(row) {
  getClassInfo(row.id).then(res => {
    detail.value = res.data || row
    detailOpen.value = true
  })
}

function handleStudents(row) {
  studentTitle.value = (row.className || '班级') + ' · 在班学生'
  studentList.value = []
  studentOpen.value = true
  studentLoading.value = true
  listClassStudents(row.id).then(res => {
    studentList.value = res.data || []
  }).finally(() => {
    studentLoading.value = false
  })
}

function copyInvite(code) {
  if (!code) return
  navigator.clipboard.writeText(String(code)).then(() => {
    proxy.$modal.msgSuccess('邀请码已复制')
  }).catch(() => {
    proxy.$modal.msgError('复制失败，请手动复制')
  })
}

function handleRefreshInvite(row) {
  proxy.$modal.confirm('刷新后旧邀请码会失效，是否继续？').then(() => {
    return refreshClassInvite(row.id)
  }).then(res => {
    const code = res.data?.inviteCode
    proxy.$modal.msgSuccess(code ? '新邀请码：' + code : '邀请码已刷新')
    getList()
  }).catch(() => {})
}

getList()
</script>
