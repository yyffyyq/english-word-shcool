<template>
  <div class="app-container">
    <el-row :gutter="16">
      <el-col :span="12">
        <el-card shadow="never">
          <template #header><span>手动分配今日新词</span></template>
          <p class="hint">按学习日为在班学生生成当日新词计划。不选日期时由后端按今天处理。定时任务每天 02:00 也会执行。</p>
          <el-form label-width="90px">
            <el-form-item label="学习日期">
              <el-date-picker v-model="assignDate" type="date" value-format="YYYY-MM-DD" placeholder="默认今天" style="width: 220px" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="assignLoading" @click="handleAssign">立即分配</el-button>
            </el-form-item>
          </el-form>
          <el-descriptions v-if="assignResult" :column="2" border size="small">
            <el-descriptions-item label="学习日">{{ assignResult.assignDate || '-' }}</el-descriptions-item>
            <el-descriptions-item label="任务数">{{ assignResult.taskCount ?? 0 }}</el-descriptions-item>
            <el-descriptions-item label="新建">{{ assignResult.createdCount ?? 0 }}</el-descriptions-item>
            <el-descriptions-item label="已存在跳过">{{ assignResult.skippedExistCount ?? 0 }}</el-descriptions-item>
            <el-descriptions-item label="空任务跳过">{{ assignResult.skippedEmptyCount ?? 0 }}</el-descriptions-item>
            <el-descriptions-item label="成功 / 部分">{{ assignResult.successCount ?? 0 }} / {{ assignResult.partialCount ?? 0 }}</el-descriptions-item>
          </el-descriptions>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="never">
          <template #header><span>手动生成复习计划</span></template>
          <p class="hint">从待复习池生成当天复习清单：昨天新学、复习答错、其余按学习时间从早到晚。定时任务每天 04:00 也会执行。</p>
          <el-form label-width="90px">
            <el-form-item label="复习日期">
              <el-date-picker v-model="reviewDate" type="date" value-format="YYYY-MM-DD" placeholder="默认今天" style="width: 220px" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="reviewLoading" @click="handleReview">生成复习</el-button>
            </el-form-item>
          </el-form>
          <el-descriptions v-if="reviewResult" :column="2" border size="small">
            <el-descriptions-item label="复习日">{{ reviewResult.reviewDate || '-' }}</el-descriptions-item>
            <el-descriptions-item label="写入总数">{{ reviewResult.totalUpsertCount ?? 0 }}</el-descriptions-item>
            <el-descriptions-item label="昨天新学">{{ reviewResult.day1FollowupCount ?? 0 }}</el-descriptions-item>
            <el-descriptions-item label="答错重来">{{ reviewResult.highWrongCount ?? 0 }}</el-descriptions-item>
            <el-descriptions-item label="曲线到期">{{ reviewResult.ebbinghausCount ?? 0 }}</el-descriptions-item>
          </el-descriptions>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never" class="block">
      <template #header><span>按单元追加今日计划</span></template>
      <p class="hint">把指定周次、单元的全部单词追加到该班在班学生的今日计划。已在今日计划中的不重复写入；已掌握的词会改回学习中。</p>
      <el-form :model="unitForm" ref="unitFormRef" :inline="true" :rules="unitRules" label-width="80px">
        <el-form-item label="班级" prop="classId">
          <el-select v-model="unitForm.classId" placeholder="请选择班级" filterable style="width: 220px">
            <el-option v-for="item in classOptions" :key="item.id" :label="classLabel(item)" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="词书" prop="bookId">
          <el-select v-model="unitForm.bookId" placeholder="请选择词书" filterable style="width: 220px">
            <el-option v-for="item in bookOptions" :key="item.id" :label="item.bookName" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="周次" prop="week">
          <el-input-number v-model="unitForm.week" :min="1" :max="99" controls-position="right" />
        </el-form-item>
        <el-form-item label="单元" prop="unitName">
          <el-input-number v-model="unitForm.unitName" :min="1" :max="99" controls-position="right" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="unitLoading" @click="handleUnit">追加到今日</el-button>
        </el-form-item>
      </el-form>
      <el-descriptions v-if="unitResult" :column="4" border size="small">
        <el-descriptions-item label="日期">{{ unitResult.assignDate || '-' }}</el-descriptions-item>
        <el-descriptions-item label="单元词数">{{ unitResult.wordCount ?? 0 }}</el-descriptions-item>
        <el-descriptions-item label="学生数">{{ unitResult.studentCount ?? 0 }}</el-descriptions-item>
        <el-descriptions-item label="新增条数">{{ unitResult.addedCount ?? 0 }}</el-descriptions-item>
      </el-descriptions>
    </el-card>

    <el-card shadow="never" class="block">
      <template #header><span>班级今日学习单词</span></template>
      <el-form :inline="true" label-width="80px">
        <el-form-item label="班级">
          <el-select v-model="todayClassId" placeholder="请选择班级" filterable style="width: 260px">
            <el-option v-for="item in classOptions" :key="item.id" :label="classLabel(item)" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" icon="Search" :loading="todayLoading" @click="handleToday">查询</el-button>
        </el-form-item>
      </el-form>
      <div v-if="todayPlan" class="today-meta">
        {{ todayPlan.assignDate || '今天' }} · 共 {{ todayPlan.wordCount ?? todayWords.length }} 个单词
      </div>
      <el-table v-loading="todayLoading" :data="todayWords">
        <el-table-column label="排序" align="center" prop="sortOrder" width="80" />
        <el-table-column label="单词" align="center" prop="wordText" min-width="140" />
        <el-table-column label="音标" align="center" prop="phonetic" min-width="140" />
        <el-table-column label="释义" align="center" prop="correctMeaning" min-width="160" />
        <el-table-column label="周次" align="center" prop="week" width="80" />
        <el-table-column label="单元" align="center" prop="unitName" width="80" />
        <el-table-column label="词书ID" align="center" prop="bookId" width="90" />
      </el-table>
    </el-card>
  </div>
</template>

<script setup name="LearnPlan">
import { runDailyAssignment, assignUnitPlan, getClassTodayPlan } from '@/api/classDailyAssignment'
import { runReviewPlan } from '@/api/studentReview'
import { listClassByPage } from '@/api/classInfo'
import { listWordBookByPage } from '@/api/wordBook'

const { proxy } = getCurrentInstance()

const classOptions = ref([])
const bookOptions = ref([])

const assignDate = ref(undefined)
const assignLoading = ref(false)
const assignResult = ref(null)

const reviewDate = ref(undefined)
const reviewLoading = ref(false)
const reviewResult = ref(null)

const unitForm = ref({
  classId: undefined,
  bookId: undefined,
  week: 1,
  unitName: 1
})
const unitRules = {
  classId: [{ required: true, message: '请选择班级', trigger: 'change' }],
  bookId: [{ required: true, message: '请选择词书', trigger: 'change' }],
  week: [{ required: true, message: '请填写周次', trigger: 'change' }],
  unitName: [{ required: true, message: '请填写单元', trigger: 'change' }]
}
const unitLoading = ref(false)
const unitResult = ref(null)

const todayClassId = ref(undefined)
const todayLoading = ref(false)
const todayPlan = ref(null)
const todayWords = ref([])

function classLabel(item) {
  const grade = item.grade ? item.grade + ' ' : ''
  return grade + (item.className || ('班级' + item.id))
}

function loadOptions() {
  listClassByPage({ pageNum: 1, pageSize: 500, sortField: 'createdAt', sortOrder: 'descend' }).then(res => {
    classOptions.value = res.data?.records || []
  })
  listWordBookByPage({ pageNum: 1, pageSize: 500, status: 'ACTIVE', sortField: 'createdAt', sortOrder: 'descend' }).then(res => {
    bookOptions.value = res.data?.records || []
  })
}

function handleAssign() {
  assignLoading.value = true
  runDailyAssignment({ assignDate: assignDate.value || undefined }).then(res => {
    assignResult.value = res.data || {}
    proxy.$modal.msgSuccess('每日新词已分配')
  }).finally(() => {
    assignLoading.value = false
  })
}

function handleReview() {
  reviewLoading.value = true
  runReviewPlan({ reviewDate: reviewDate.value || undefined }).then(res => {
    reviewResult.value = res.data || {}
    proxy.$modal.msgSuccess('复习计划已生成')
  }).finally(() => {
    reviewLoading.value = false
  })
}

function handleUnit() {
  proxy.$refs.unitFormRef.validate(valid => {
    if (!valid) return
    unitLoading.value = true
    assignUnitPlan({ ...unitForm.value }).then(res => {
      unitResult.value = res.data || {}
      proxy.$modal.msgSuccess('单元单词已追加到今日计划')
    }).finally(() => {
      unitLoading.value = false
    })
  })
}

function handleToday() {
  if (!todayClassId.value) {
    proxy.$modal.msgError('请先选择班级')
    return
  }
  todayLoading.value = true
  getClassTodayPlan(todayClassId.value).then(res => {
    todayPlan.value = res.data || { words: [] }
    todayWords.value = todayPlan.value.words || []
  }).finally(() => {
    todayLoading.value = false
  })
}

loadOptions()
</script>

<style scoped>
.hint {
  margin: 0 0 16px;
  color: #909399;
  font-size: 13px;
  line-height: 1.6;
}

.block {
  margin-top: 16px;
}

.today-meta {
  margin-bottom: 12px;
  color: #606266;
}
</style>
