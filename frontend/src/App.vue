<template>
  <Login v-if="!token" @logged="onLogged" />
  <el-container v-else style="height: 100vh">
    <el-aside width="210px" style="background:#1f2937">
      <div style="color:#fff;padding:20px 16px;font-size:16px;font-weight:600;line-height:1.5">
        旧衣物回收捐赠<br/>批次追踪管理系统
      </div>
      <el-menu :default-active="view" @select="view = $event" background-color="#1f2937"
               text-color="#cbd5e1" active-text-color="#ffffff" style="border:none">
        <el-menu-item index="batch">批次与作业</el-menu-item>
        <el-menu-item index="trace">批次溯源</el-menu-item>
        <el-menu-item index="donation">捐赠申请与出库</el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header style="display:flex;align-items:center;justify-content:space-between;border-bottom:1px solid #e5e7eb">
        <span style="font-weight:500">基于批次追踪的旧衣物回收捐赠管理系统</span>
        <span>当前用户：{{ username }} &nbsp;
          <el-button size="small" @click="logout">退出</el-button>
        </span>
      </el-header>
      <el-main style="background:#f5f7fa">
        <BatchView v-if="view === 'batch'" />
        <TraceView v-else-if="view === 'trace'" />
        <DonationView v-else />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { ref } from 'vue'
import Login from './views/Login.vue'
import BatchView from './views/BatchView.vue'
import TraceView from './views/TraceView.vue'
import DonationView from './views/DonationView.vue'

const token = ref(localStorage.getItem('token'))
const username = ref(localStorage.getItem('username') || '')
const view = ref('batch')

function onLogged(data) {
  token.value = data.token
  username.value = data.user.realName
}
function logout() {
  localStorage.clear()
  token.value = ''
}
</script>
