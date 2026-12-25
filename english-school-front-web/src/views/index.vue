<template>
  <div class="app-container home">
    <h2>英语学堂管理后台</h2>
    <p class="intro">管理员在这里审批教师、查看班级，并维护平台词书与学习计划。</p>

    <el-row :gutter="16" v-loading="loading">
      <el-col :xs="24" :sm="12" :md="8" :lg="4" v-for="item in cards" :key="item.key">
        <el-card shadow="hover" class="stat-card" @click="go(item.path)">
          <div class="stat-label">{{ item.label }}</div>
          <div class="stat-value">{{ item.value }}</div>
          <div class="stat-extra">{{ item.extra }}</div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16" class="quick-row">
      <el-col :span="24">
        <el-card shadow="never">
          <template #header><span>待办入口</span></template>
          <el-space wrap>
            <el-button type="primary" plain @click="go('/approval/teacher')">教师审批</el-button>
            <el-button plain @click="go('/class/info')">班级列表</el-button>
            <el-button plain @click="go('/class/task')">词书任务</el-button>
            <el-button plain @click="go('/word/book')">词书管理</el-button>
            <el-button plain @click="go('/learn/plan')">计划运维</el-button>
          </el-space>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup name="Index">
import { listTeacherApprovalByPage } from '@/api/teacherApproval'
import { listClassByPage } from '@/api/classInfo'
import { listWordBookByPage } from '@/api/wordBook'

const router = useRouter()
const loading = ref(false)
const stats = ref({
  pending: 0,
  teachers: 0,
  classes: 0,
  students: 0,
  books: 0
})

const cards = computed(() => [
  { key: 'pending', label: '待审批教师', value: stats.value.pending, extra: '去处理申请', path: '/approval/teacher' },
  { key: 'teachers', label: '已通过教师', value: stats.value.teachers, extra: '审批记录', path: '/approval/teacher' },
  { key: 'classes', label: '班级', value: stats.value.classes, extra: '查看班级', path: '/class/info' },
  { key: 'students', label: '在班学生', value: stats.value.students, extra: '按班级汇总', path: '/class/info' },
  { key: 'books', label: '词书', value: stats.value.books, extra: '管理词书', path: '/word/book' }
])

function go(path) {
  router.push(path)
}

function totalOf(res) {
  return Number(res?.data?.totalRow || 0)
}

async function loadStudentAndClass() {
  let pageNum = 1
  let fetched = 0
  let classCount = 0
  let studentCount = 0
  do {
    const res = await listClassByPage({ pageNum, pageSize: 200 })
    const page = res.data || {}
    const records = page.records || []
    classCount = Number(page.totalRow || 0)
    records.forEach(item => {
      studentCount += Number(item.studentCount || 0)
    })
    fetched += records.length
    pageNum += 1
    if (!records.length) break
  } while (fetched < classCount && pageNum <= 20)
  return { classCount, studentCount }
}

function loadStats() {
  loading.value = true
  Promise.allSettled([
    listTeacherApprovalByPage({ pageNum: 1, pageSize: 1, status: 'PENDING' }),
    listTeacherApprovalByPage({ pageNum: 1, pageSize: 1, status: 'APPROVED' }),
    listWordBookByPage({ pageNum: 1, pageSize: 1 }),
    loadStudentAndClass()
  ]).then(([pending, approved, books, classStat]) => {
    if (pending.status === 'fulfilled') stats.value.pending = totalOf(pending.value)
    if (approved.status === 'fulfilled') stats.value.teachers = totalOf(approved.value)
    if (books.status === 'fulfilled') stats.value.books = totalOf(books.value)
    if (classStat.status === 'fulfilled') {
      stats.value.classes = classStat.value.classCount
      stats.value.students = classStat.value.studentCount
    }
  }).finally(() => {
    loading.value = false
  })
}

loadStats()
</script>

<style scoped lang="scss">
.home {
  h2 {
    margin: 0 0 8px;
    font-size: 22px;
  }

  .intro {
    margin: 0 0 16px;
    color: #606266;
  }
}

.stat-card {
  margin-bottom: 16px;
  cursor: pointer;
}

.stat-label {
  color: #909399;
  font-size: 13px;
}

.stat-value {
  margin: 8px 0 4px;
  font-size: 28px;
  font-weight: 600;
  color: #303133;
}

.stat-extra {
  color: #409eff;
  font-size: 12px;
}

.quick-row {
  margin-top: 4px;
}
</style>
