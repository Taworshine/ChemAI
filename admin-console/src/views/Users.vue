<template>
  <div>
    <div class="bar">
      <el-input v-model="keyword" placeholder="按用户名 / 姓名搜索" clearable style="width: 220px" @keyup.enter="load" />
      <el-select v-model="roleFilter" placeholder="角色" clearable style="width: 110px">
        <el-option label="教师" value="TEACHER" /><el-option label="学生" value="STUDENT" /><el-option label="管理员" value="ADMIN" />
      </el-select>
      <el-select v-model="statusFilter" placeholder="审核状态" clearable style="width: 120px">
        <el-option label="待审核" value="PENDING" /><el-option label="已通过" value="APPROVED" /><el-option label="已驳回" value="REJECTED" />
      </el-select>
      <el-button type="primary" @click="load">查询</el-button>
      <el-button @click="openClasses">班级管理</el-button>
      <el-button type="success" @click="openEdit(null)">新增用户</el-button>
    </div>

    <el-alert title="教师须指定一个学科和一个或多个任教班级；自助注册账号须审核后才能登录。" type="info" :closable="false" class="review-tip" />
    <el-table :data="rows" border stripe>
      <el-table-column prop="id" label="ID" width="60" />
      <el-table-column prop="username" label="用户名" width="115" />
      <el-table-column prop="realName" label="姓名" width="95" />
      <el-table-column label="角色" width="85"><template #default="{ row }"><el-tag :type="row.role === 'ADMIN' ? 'danger' : row.role === 'TEACHER' ? 'primary' : 'success'">{{ { ADMIN: '管理员', TEACHER: '教师', STUDENT: '学生' }[row.role] || row.role }}</el-tag></template></el-table-column>
      <el-table-column label="审核状态" width="100"><template #default="{ row }"><el-tooltip :content="row.rejectReason" :disabled="!row.rejectReason"><el-tag :type="statusType(row.approvalStatus)" effect="plain">{{ statusText(row.approvalStatus) }}</el-tag></el-tooltip></template></el-table-column>
      <el-table-column prop="className" label="班级" min-width="150" show-overflow-tooltip />
      <el-table-column prop="subject" label="学科" width="80" />
      <el-table-column prop="createTime" label="创建时间" min-width="145" />
      <el-table-column label="操作" width="280" fixed="right">
        <template #default="{ row }">
          <el-button v-if="row.role !== 'ADMIN' && row.approvalStatus !== 'APPROVED'" size="small" type="success" @click="review(row, 'APPROVE')">通过</el-button>
          <el-button v-if="row.role !== 'ADMIN' && row.approvalStatus !== 'REJECTED'" size="small" type="warning" @click="review(row, 'REJECT')">驳回</el-button>
          <el-button size="small" @click="openEdit(row)">编辑</el-button>
          <el-popconfirm title="确定删除该用户？" @confirm="del(row)"><template #reference><el-button size="small" type="danger">删除</el-button></template></el-popconfirm>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dlg" :title="form.id ? '编辑用户' : '新增用户'" width="470px">
      <el-form label-width="90px">
        <el-form-item label="用户名"><el-input v-model="form.username" :disabled="!!form.id" maxlength="50" /></el-form-item>
        <el-form-item :label="form.id ? '重置密码' : '密码'"><el-input v-model="form.password" type="password" maxlength="18" show-password :placeholder="form.id ? '留空则不修改；填写时为 6~18 位' : '6~18 位'" /></el-form-item>
        <el-form-item label="姓名"><el-input v-model="form.realName" /></el-form-item>
        <el-form-item label="角色"><el-select v-model="form.role"><el-option label="教师" value="TEACHER" /><el-option label="学生" value="STUDENT" /><el-option v-if="form.id" label="管理员" value="ADMIN" /></el-select></el-form-item>
        <el-form-item v-if="form.role === 'STUDENT'" label="班级"><el-input v-model="form.className" /></el-form-item>
        <template v-if="form.role === 'TEACHER'">
          <el-form-item label="任教学科" required><el-select v-model="form.subject" style="width:100%"><el-option v-for="s in subjects" :key="s" :label="s" :value="s" /></el-select></el-form-item>
          <el-form-item label="任教班级" required><el-select v-model="form.classIds" multiple collapse-tags collapse-tags-tooltip style="width:100%"><el-option v-for="c in classes" :key="c.id" :label="c.name" :value="c.id" /></el-select></el-form-item>
        </template>
      </el-form>
      <template #footer><el-button @click="dlg = false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存</el-button></template>
    </el-dialog>

    <el-dialog v-model="classDlg" title="班级管理" width="520px">
      <div class="class-add"><el-input v-model="newClass" placeholder="例如：高一（3）班" maxlength="100" /><el-button type="primary" @click="addClass">新增班级</el-button></div>
      <el-table :data="classes" border>
        <el-table-column prop="id" label="ID" width="70" /><el-table-column prop="name" label="班级名称" />
        <el-table-column label="操作" width="150"><template #default="{ row }"><el-button size="small" @click="renameClass(row)">重命名</el-button><el-button size="small" type="danger" @click="removeClass(row)">删除</el-button></template></el-table-column>
      </el-table>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '../api'

const subjects = ['语文', '数学', '英语', '物理', '化学', '生物', '历史', '地理', '政治']
const rows = ref([]), classes = ref([])
const keyword = ref(''), roleFilter = ref(''), statusFilter = ref('')
const dlg = ref(false), classDlg = ref(false), saving = ref(false), newClass = ref('')
const form = reactive({})
const statusText = status => ({ PENDING: '待审核', REJECTED: '已驳回', APPROVED: '已通过' }[status] || '已通过')
const statusType = status => ({ PENDING: 'warning', REJECTED: 'danger', APPROVED: 'success' }[status] || 'success')

async function load() {
  const [users, classRes] = await Promise.all([
    http.get('/dbadmin/users', { params: { keyword: keyword.value || undefined, role: roleFilter.value || undefined, approvalStatus: statusFilter.value || undefined } }),
    http.get('/dbadmin/classes')
  ])
  rows.value = users.data
  classes.value = classRes.data
}
function openEdit(row) {
  Object.keys(form).forEach(k => delete form[k])
  if (row) Object.assign(form, { ...row, classIds: [...(row.classIds || [])], password: '' })
  else Object.assign(form, { role: 'STUDENT', classIds: [], subject: '' })
  dlg.value = true
}
async function save() {
  if ((!form.id || form.password) && (form.password.length < 6 || form.password.length > 18)) return ElMessage.warning('密码长度须为 6~18 位')
  if (form.role === 'TEACHER' && !form.subject) return ElMessage.warning('请选择任教学科')
  if (form.role === 'TEACHER' && !form.classIds?.length) return ElMessage.warning('请至少选择一个任教班级')
  saving.value = true
  try {
    if (form.id) await http.put(`/dbadmin/users/${form.id}`, form)
    else await http.post('/dbadmin/users', form)
    ElMessage.success('已保存'); dlg.value = false; await load()
  } finally { saving.value = false }
}
async function review(row, action) {
  let reason = ''
  if (action === 'REJECT') {
    const result = await ElMessageBox.prompt('可填写驳回原因，登录时会看到该提示。', `驳回 ${row.username}`, { confirmButtonText: '确认驳回', cancelButtonText: '取消', inputType: 'textarea', inputValidator: value => !value || value.length <= 500 || '驳回原因不能超过 500 字' })
    reason = result.value || ''
  } else await ElMessageBox.confirm(`确认允许 ${row.username} 登录系统？`, '审核通过', { confirmButtonText: '通过', cancelButtonText: '取消' })
  await http.put(`/dbadmin/users/${row.id}/review`, { action, reason })
  ElMessage.success(action === 'APPROVE' ? '审核已通过' : '已驳回该账号'); load()
}
async function del(row) { await http.delete(`/dbadmin/users/${row.id}`); ElMessage.success('已删除'); load() }
async function openClasses() { classDlg.value = true; const res = await http.get('/dbadmin/classes'); classes.value = res.data }
async function addClass() {
  if (!newClass.value.trim()) return ElMessage.warning('请输入班级名称')
  await http.post('/dbadmin/classes', { name: newClass.value.trim() }); newClass.value = ''; await openClasses()
}
async function renameClass(row) {
  const { value } = await ElMessageBox.prompt('请输入新的班级名称', '重命名班级', { inputValue: row.name })
  await http.put(`/dbadmin/classes/${row.id}`, { name: value }); await openClasses(); await load()
}
async function removeClass(row) {
  await ElMessageBox.confirm(`确认删除“${row.name}”？已分配教师的班级不能删除。`, '删除班级', { type: 'warning' })
  await http.delete(`/dbadmin/classes/${row.id}`); await openClasses()
}
onMounted(load)
</script>

<style scoped>
.bar { display: flex; gap: 12px; margin-bottom: 16px; flex-wrap: wrap; }
.review-tip { margin-bottom: 14px; }
.class-add { display: flex; gap: 10px; margin-bottom: 16px; }
</style>
