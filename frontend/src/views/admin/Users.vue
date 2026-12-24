<template>
  <div class="admin-users">
    <div class="page-head"><div><h2>教师学科与班级分配</h2><p class="faint">每位教师指定一个学科，可任教多个班级；题库、本体图谱和会议权限据此隔离。</p></div><el-button :icon="Refresh" circle @click="load" /></div>
    <el-card shadow="never" class="table-card">
      <el-table :data="teachers" v-loading="loading" style="width:100%">
        <el-table-column prop="id" label="ID" width="65" /><el-table-column prop="username" label="账号" width="120" /><el-table-column prop="realName" label="姓名" width="110" />
        <el-table-column label="任教学科" min-width="170"><template #default="{ row }"><el-select v-model="subjectDrafts[row.id]" placeholder="选择学科" style="width:145px"><el-option v-for="s in subjects" :key="s" :label="s" :value="s" /></el-select></template></el-table-column>
        <el-table-column label="任教班级（可多选）" min-width="300"><template #default="{ row }"><el-select v-model="classDrafts[row.id]" multiple collapse-tags collapse-tags-tooltip placeholder="至少一个班级" style="width:100%"><el-option v-for="c in classes" :key="c.id" :label="c.name" :value="c.id" /></el-select></template></el-table-column>
        <el-table-column label="操作" width="100" fixed="right"><template #default="{ row }"><el-button type="primary" size="small" @click="save(row)">保存</el-button></template></el-table-column>
      </el-table>
    </el-card>
  </div>
</template>
<script setup>
import { ref, onMounted } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import api from '../../api'
const teachers = ref([]), subjects = ref([]), classes = ref([])
const subjectDrafts = ref({}), classDrafts = ref({}), loading = ref(false)
async function load() {
  loading.value = true
  try {
    const [t, s, c] = await Promise.all([api.get('/admin/teachers'), api.get('/admin/subjects'), api.get('/admin/classes')])
    teachers.value = t.data || []; subjects.value = s.data || []; classes.value = c.data || []
    const sd = {}, cd = {}
    for (const teacher of teachers.value) { sd[teacher.id] = teacher.subject || ''; cd[teacher.id] = [...(teacher.classIds || [])] }
    subjectDrafts.value = sd; classDrafts.value = cd
  } finally { loading.value = false }
}
async function save(row) {
  if (!subjectDrafts.value[row.id]) return ElMessage.warning('请选择任教学科')
  if (!classDrafts.value[row.id]?.length) return ElMessage.warning('请至少选择一个任教班级')
  await Promise.all([
    api.put(`/admin/teachers/${row.id}/subject`, { subject: subjectDrafts.value[row.id] }),
    api.put(`/admin/teachers/${row.id}/classes`, { classIds: classDrafts.value[row.id] })
  ])
  ElMessage.success('教师学科和任教班级已保存'); load()
}
onMounted(load)
</script>
<style scoped>
.admin-users { padding:4px; }.page-head { display:flex;justify-content:space-between;align-items:flex-start;margin-bottom:16px; }.page-head h2 { margin:0 0 6px;font-size:20px; }.faint { color:#86909c;font-size:13px;margin:0; }.table-card { border-radius:10px; }
</style>
