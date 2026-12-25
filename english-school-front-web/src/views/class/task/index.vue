<template>
  <div class="app-container">
    <el-form :model="queryParams" ref="queryRef" :inline="true" v-show="showSearch" label-width="80px">
      <el-form-item label="班级" prop="classId">
        <el-select v-model="queryParams.classId" placeholder="全部班级" clearable filterable style="width: 220px">
          <el-option v-for="item in classOptions" :key="item.id" :label="classLabel(item)" :value="item.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="词书" prop="bookId">
        <el-select v-model="queryParams.bookId" placeholder="全部词书" clearable filterable style="width: 220px">
          <el-option v-for="item in bookOptions" :key="item.id" :label="item.bookName" :value="item.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" placeholder="任务状态" clearable style="width: 140px">
          <el-option label="生效中" value="ACTIVE" />
          <el-option label="已停止" value="STOPPED" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button icon="Refresh" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5">
        <el-button type="primary" plain icon="Plus" @click="handleBind">绑定词书</el-button>
      </el-col>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="getList"></right-toolbar>
    </el-row>

    <el-table v-loading="loading" :data="taskList">
      <el-table-column label="ID" align="center" prop="id" width="80" />
      <el-table-column label="班级" align="center" min-width="160" :show-overflow-tooltip="true">
        <template #default="scope">{{ className(scope.row.classId) }}</template>
      </el-table-column>
      <el-table-column label="词书" align="center" min-width="160" :show-overflow-tooltip="true">
        <template #default="scope">{{ bookName(scope.row.bookId) }}</template>
      </el-table-column>
      <el-table-column label="每日新词" align="center" prop="dailyNewCount" width="100" />
      <el-table-column label="开始日期" align="center" prop="startDate" width="120">
        <template #default="scope"><span>{{ scope.row.startDate || '-' }}</span></template>
      </el-table-column>
      <el-table-column label="结束日期" align="center" prop="endDate" width="120">
        <template #default="scope"><span>{{ scope.row.endDate || '-' }}</span></template>
      </el-table-column>
      <el-table-column label="状态" align="center" prop="status" width="100">
        <template #default="scope">
          <el-tag v-if="scope.row.status === 'ACTIVE'" type="success">生效中</el-tag>
          <el-tag v-else-if="scope.row.status === 'STOPPED'" type="info">已停止</el-tag>
          <el-tag v-else>{{ scope.row.status || '-' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建人" align="center" prop="createdBy" width="90" />
      <el-table-column label="创建时间" align="center" prop="createdAt" width="170">
        <template #default="scope"><span>{{ parseTime(scope.row.createdAt) }}</span></template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="120">
        <template #default="scope">
          <el-button
            v-if="scope.row.status !== 'STOPPED'"
            link
            type="danger"
            icon="CircleClose"
            @click="handleUnbind(scope.row)"
          >解除</el-button>
          <span v-else>-</span>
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

    <el-dialog title="绑定词书" v-model="open" width="520px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
        <el-form-item label="班级" prop="classId">
          <el-select v-model="form.classId" placeholder="请选择班级" filterable style="width: 100%">
            <el-option v-for="item in classOptions" :key="item.id" :label="classLabel(item)" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="词书" prop="bookId">
          <el-select v-model="form.bookId" placeholder="请选择词书" filterable style="width: 100%">
            <el-option v-for="item in bookOptions" :key="item.id" :label="item.bookName" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="每日新词数" prop="dailyNewCount">
          <el-input-number v-model="form.dailyNewCount" :min="1" :max="200" controls-position="right" />
        </el-form-item>
        <el-form-item label="开始日期" prop="startDate">
          <el-date-picker v-model="form.startDate" type="date" value-format="YYYY-MM-DD" placeholder="可选" style="width: 100%" />
        </el-form-item>
        <el-form-item label="结束日期" prop="endDate">
          <el-date-picker v-model="form.endDate" type="date" value-format="YYYY-MM-DD" placeholder="可选" style="width: 100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button type="primary" :loading="submitLoading" @click="submitForm">确定</el-button>
          <el-button @click="open = false">取消</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="ClassWordTask">
import { listClassWordTaskByPage, bindClassWordTask, unbindClassWordTask } from '@/api/classWordTask'
import { listClassByPage } from '@/api/classInfo'
import { listWordBookByPage } from '@/api/wordBook'

const { proxy } = getCurrentInstance()

const taskList = ref([])
const classOptions = ref([])
const bookOptions = ref([])
const loading = ref(false)
const showSearch = ref(true)
const total = ref(0)
const open = ref(false)
const submitLoading = ref(false)

const queryParams = ref({
  pageNum: 1,
  pageSize: 10,
  classId: undefined,
  bookId: undefined,
  status: undefined,
  sortField: 'createdAt',
  sortOrder: 'descend'
})

const form = ref({
  classId: undefined,
  bookId: undefined,
  dailyNewCount: 10,
  startDate: undefined,
  endDate: undefined
})

const rules = {
  classId: [{ required: true, message: '请选择班级', trigger: 'change' }],
  bookId: [{ required: true, message: '请选择词书', trigger: 'change' }],
  dailyNewCount: [{ required: true, message: '请填写每日新词数', trigger: 'change' }]
}

function classLabel(item) {
  const grade = item.grade ? item.grade + ' ' : ''
  return grade + (item.className || ('班级' + item.id))
}

function className(id) {
  const found = classOptions.value.find(item => item.id === id)
  return found ? classLabel(found) : (id || '-')
}

function bookName(id) {
  const found = bookOptions.value.find(item => item.id === id)
  return found ? found.bookName : (id || '-')
}

function loadOptions() {
  listClassByPage({ pageNum: 1, pageSize: 500, sortField: 'createdAt', sortOrder: 'descend' }).then(res => {
    classOptions.value = res.data?.records || []
  })
  listWordBookByPage({ pageNum: 1, pageSize: 500, status: 'ACTIVE', sortField: 'createdAt', sortOrder: 'descend' }).then(res => {
    bookOptions.value = res.data?.records || []
  })
}

function getList() {
  loading.value = true
  listClassWordTaskByPage(queryParams.value).then(res => {
    const page = res.data || {}
    taskList.value = page.records || []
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

function handleBind() {
  form.value = {
    classId: undefined,
    bookId: undefined,
    dailyNewCount: 10,
    startDate: undefined,
    endDate: undefined
  }
  open.value = true
  nextTick(() => proxy.resetForm('formRef'))
}

function submitForm() {
  proxy.$refs.formRef.validate(valid => {
    if (!valid) return
    if (form.value.startDate && form.value.endDate && form.value.endDate < form.value.startDate) {
      proxy.$modal.msgError('结束日期不能早于开始日期')
      return
    }
    submitLoading.value = true
    bindClassWordTask({
      classId: form.value.classId,
      bookId: form.value.bookId,
      dailyNewCount: form.value.dailyNewCount,
      startDate: form.value.startDate || undefined,
      endDate: form.value.endDate || undefined
    }).then(() => {
      proxy.$modal.msgSuccess('词书已绑定')
      open.value = false
      getList()
    }).finally(() => {
      submitLoading.value = false
    })
  })
}

function handleUnbind(row) {
  const name = bookName(row.bookId)
  proxy.$modal.confirm('解除后任务状态变为已停止，历史记录会保留。确认解除「' + name + '」？').then(() => {
    return unbindClassWordTask(row.id)
  }).then(() => {
    proxy.$modal.msgSuccess('已解除绑定')
    getList()
  }).catch(() => {})
}

loadOptions()
getList()
</script>
