<template>
  <div>
    <el-tabs v-model="tab">
      <el-tab-pane label="用户管理（注册/资料/批量导入导出）" name="users">
        <el-card>
          <div style="display:flex;gap:10px;margin-bottom:12px;flex-wrap:wrap">
            <el-input v-model="keyword" placeholder="用户名/姓名/手机号" style="width:220px" clearable />
            <el-select v-model="status" placeholder="状态" style="width:110px" clearable>
              <el-option label="启用" :value="1" /><el-option label="停用" :value="0" />
            </el-select>
            <el-button type="primary" @click="loadUsers">查询</el-button>
            <el-button type="success" @click="importVisible = true">批量导入 CSV</el-button>
            <el-button @click="exportCsv">批量导出 CSV</el-button>
            <el-button @click="profileVisible = true">修改本人资料</el-button>
          </div>
          <el-table :data="users" border size="small" v-loading="loading">
            <el-table-column prop="id" label="ID" width="60" />
            <el-table-column prop="username" label="用户名" width="120" />
            <el-table-column prop="realName" label="姓名" width="130" />
            <el-table-column prop="phone" label="手机号" width="140" />
            <el-table-column prop="email" label="邮箱" width="170" />
            <el-table-column prop="orgType" label="数据权限归属" width="120" />
            <el-table-column label="状态" width="80">
              <template #default="{ row }">
                <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="createdAt" label="注册时间" width="160" />
            <el-table-column label="操作" fixed="right" width="90">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="toggleStatus(row)">
                  {{ row.status === 1 ? '停用' : '启用' }}
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="管理员权限分级（角色-权限-菜单）" name="perms">
        <el-card>
          <div style="display:flex;gap:16px">
            <div style="width:200px;border-right:1px solid #e5e7eb;padding-right:12px">
              <div style="font-size:13px;margin-bottom:8px;color:#475569">选择角色</div>
              <el-menu :default-active="String(selectedRole)" @select="onSelectRole">
                <el-menu-item v-for="r in roles" :key="r.id" :index="String(r.id)">
                  {{ r.roleName }} ({{ r.roleCode }})
                </el-menu-item>
              </el-menu>
            </div>
            <div style="flex:1">
              <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px">
                <span style="font-size:13px">勾选该角色可访问的菜单、按钮与接口权限</span>
                <el-button type="primary" size="small" @click="savePerms">保存授权</el-button>
              </div>
              <el-tree ref="treeRef" :data="permTree" show-checkbox node-key="id"
                       :default-expand-all="true" :props="{ label: 'permName', children: 'children' }" />
            </div>
          </div>
        </el-card>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="importVisible" title="批量导入用户（CSV，兼容 Excel）" width="520px">
      <div style="font-size:12px;color:#64748b;margin-bottom:8px">
        格式：username,password,realName,phone,email,roleCode（首行为表头；重复用户名自动跳过并汇报）
      </div>
      <el-input type="file" accept=".csv,text/csv" @change="onFile" />
      <el-input v-model="csvText" type="textarea" :rows="7" style="margin-top:10px"
                placeholder="username,password,realName,phone,email,roleCode&#10;zhangsan,123456,张三,13800001234,,USER" />
      <template #footer>
        <el-button @click="importVisible = false">取消</el-button>
        <el-button type="primary" @click="submitImport">执行导入</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="profileVisible" title="修改本人资料" width="460px">
      <el-form :model="profileForm" label-width="90px">
        <el-form-item label="姓名"><el-input v-model="profileForm.realName" /></el-form-item>
        <el-form-item label="手机号"><el-input v-model="profileForm.phone" /></el-form-item>
        <el-form-item label="邮箱"><el-input v-model="profileForm.email" /></el-form-item>
        <el-form-item label="默认地址"><el-input v-model="profileForm.defaultAddress" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="profileVisible = false">取消</el-button>
        <el-button type="primary" @click="saveProfile">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, nextTick } from 'vue'
import api from '../api'
import { ElMessage } from 'element-plus'

const tab = ref('users')
const keyword = ref('')
const status = ref(null)
const users = ref([])
const loading = ref(false)
const importVisible = ref(false)
const csvText = ref('')
const profileVisible = ref(false)
const profileForm = reactive({ realName: '', phone: '', email: '', defaultAddress: '' })
const roles = ref([])
const perms = ref([])
const selectedRole = ref(null)
const treeRef = ref(null)

async function loadUsers() {
  loading.value = true
  try {
    users.value = await api.get('/users', { params: { keyword: keyword.value, status: status.value } })
  } finally { loading.value = false }
}
async function toggleStatus(row) {
  await api.put(`/users/${row.id}/status`, null, { params: { status: row.status === 1 ? 0 : 1 } })
  ElMessage.success('状态已更新')
  await loadUsers()
}
function exportCsv() {
  const a = document.createElement('a')
  a.href = '/api/users/export'
  a.download = 'users.csv'
  a.click()
}
async function onFile(e) {
  const file = e.target.files?.[0]
  if (file) csvText.value = await file.text()
}
async function submitImport() {
  const lines = csvText.value.trim().split(/\r?\n/).filter(Boolean)
  if (lines.length < 2) { ElMessage.warning('请填写表头与至少一行数据'); return }
  const head = lines[0].split(',').map(s => s.trim())
  const rows = lines.slice(1).map(l => {
    const vals = l.split(',').map(s => s.trim().replace(/^"|"$/g, ''))
    const o = {}
    head.forEach((h, i) => { o[h] = vals[i] })
    return o
  })
  const res = await api.post('/users/import', rows)
  ElMessage.success(`导入成功 ${res.success} 条，失败 ${res.failed} 条`)
  if (res.errors?.length) console.warn(res.errors)
  importVisible.value = false
  await loadUsers()
}
async function saveProfile() {
  await api.put('/users/me/profile', profileForm)
  ElMessage.success('资料已更新')
  profileVisible.value = false
}
async function loadPerms() {
  roles.value = await api.get('/roles')
  perms.value = await api.get('/permissions')
  if (roles.value.length) {
    selectedRole.value = roles.value[0].id
    await onSelectRole(String(selectedRole.value))
  }
}
const permTree = computed(() => {
  const map = new Map()
  perms.value.forEach(p => map.set(p.id, { ...p, children: [] }))
  const roots = []
  perms.value.forEach(p => {
    const node = map.get(p.id)
    if (p.parentId && map.has(p.parentId)) map.get(p.parentId).children.push(node)
    else roots.push(node)
  })
  return roots
})
async function onSelectRole(id) {
  selectedRole.value = Number(id)
  const res = await api.get(`/roles/${id}/permissions`)
  await nextTick()
  treeRef.value?.setCheckedKeys(res.permissionIds || [])
}
async function savePerms() {
  const ids = treeRef.value ? [...treeRef.value.getCheckedKeys(), ...treeRef.value.getHalfCheckedKeys()] : []
  await api.put(`/roles/${selectedRole.value}/permissions`, ids)
  ElMessage.success('角色权限已更新')
}
loadUsers()
loadPerms()
</script>
