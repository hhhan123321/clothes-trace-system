<template>
  <div style="height:100vh;display:flex;align-items:center;justify-content:center;background:#f5f7fa">
    <el-card style="width:440px">
      <h2 style="margin:0 0 8px;text-align:center">旧衣物回收捐赠与批次追踪系统</h2>
      <p style="color:#64748b;text-align:center;font-size:13px;margin-bottom:20px">
        数据库系统课程设计演示原型
      </p>
      <el-tabs v-model="tab">
        <el-tab-pane label="登录" name="login">
          <el-form :model="form" label-width="70px" @keyup.enter="submit">
            <el-form-item label="账号"><el-input v-model="form.username" placeholder="admin" /></el-form-item>
            <el-form-item label="密码"><el-input v-model="form.password" type="password" placeholder="123456" show-password /></el-form-item>
            <el-button type="primary" style="width:100%" :loading="loading" @click="submit">登录</el-button>
          </el-form>
        </el-tab-pane>
        <el-tab-pane label="用户注册" name="register">
          <el-form :model="reg" label-width="85px">
            <el-form-item label="用户名"><el-input v-model="reg.username" placeholder="自定义账号" /></el-form-item>
            <el-form-item label="密码"><el-input v-model="reg.password" type="password" show-password placeholder="不少于6位" /></el-form-item>
            <el-form-item label="姓名"><el-input v-model="reg.realName" /></el-form-item>
            <el-form-item label="手机号"><el-input v-model="reg.phone" /></el-form-item>
            <el-form-item label="默认地址"><el-input v-model="reg.defaultAddress" /></el-form-item>
            <el-button type="success" style="width:100%" :loading="loading" @click="register">注册并登录</el-button>
          </el-form>
        </el-tab-pane>
      </el-tabs>
      <p style="color:#94a3b8;font-size:12px;margin-top:12px;text-align:center;line-height:1.6">
        管理员 admin / 回收员 courier01 / C端用户 user01 / 内容运营 ops01<br/>演示密码均为 123456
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
const tab = ref('login')
const form = reactive({ username: 'admin', password: '123456' })
const reg = reactive({ username: '', password: '', realName: '', phone: '', defaultAddress: '' })

function saveSession(data) {
  localStorage.setItem('token', data.token)
  localStorage.setItem('username', data.user.realName)
  emit('logged', data)
}

async function submit() {
  loading.value = true
  try {
    const data = await api.post('/auth/login', form)
    saveSession(data)
    ElMessage.success('登录成功')
  } finally {
    loading.value = false
  }
}

async function register() {
  loading.value = true
  try {
    const data = await api.post('/auth/register', reg)
    saveSession(data)
    ElMessage.success('注册成功，已自动登录')
  } finally {
    loading.value = false
  }
}
</script>
