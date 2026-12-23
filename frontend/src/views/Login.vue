<template>
  <div style="height:100vh;display:flex;align-items:center;justify-content:center;background:#f5f7fa">
    <el-card style="width:420px">
      <h2 style="margin:0 0 8px;text-align:center">旧衣物回收捐赠批次追踪系统</h2>
      <p style="color:#64748b;text-align:center;font-size:13px;margin-bottom:24px">
        数据库系统课程设计演示原型
      </p>
      <el-form :model="form" label-width="70px" @keyup.enter="submit">
        <el-form-item label="账号"><el-input v-model="form.username" placeholder="admin" /></el-form-item>
        <el-form-item label="密码"><el-input v-model="form.password" type="password" placeholder="123456" show-password /></el-form-item>
        <el-button type="primary" style="width:100%" :loading="loading" @click="submit">登录</el-button>
      </el-form>
      <p style="color:#94a3b8;font-size:12px;margin-top:16px;text-align:center">
        演示账号：admin / point01 / warehouse / sorter / approver / org01，密码均为 123456
      </p>
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive } from 'vue'
import api from '../api'
import { ElMessage } from 'element-plus'

const emit = defineEmits(['logged'])
const loading = ref(false)
const form = reactive({ username: 'admin', password: '123456' })

async function submit() {
  loading.value = true
  try {
    const data = await api.post('/auth/login', form)
    localStorage.setItem('token', data.token)
    localStorage.setItem('username', data.user.realName)
    emit('logged', data)
    ElMessage.success('登录成功')
  } finally {
    loading.value = false
  }
}
</script>
