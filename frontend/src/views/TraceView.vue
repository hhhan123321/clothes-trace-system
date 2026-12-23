<template>
  <div>
    <el-card>
      <template #header>批次全链路溯源（递归 CTE 查询血缘）</template>
      <el-input v-model="batchNo" placeholder="输入批次号，如 RK-20261223-C01-001" style="width:340px;margin-right:10px"
                @keyup.enter="search" />
      <el-button type="primary" @click="search">查询溯源</el-button>
    </el-card>

    <div v-if="data.batch" style="margin-top:14px">
      <el-card>
        <template #header>批次主档：{{ data.batch.batchNo }}</template>
        <el-descriptions :column="4" border size="small">
          <el-descriptions-item label="状态">{{ data.batch.status }}</el-descriptions-item>
          <el-descriptions-item label="在管重量">{{ data.batch.weightKg }} kg</el-descriptions-item>
          <el-descriptions-item label="在管件数">{{ data.batch.quantity }}</el-descriptions-item>
          <el-descriptions-item label="初始重量">{{ data.batch.originWeightKg }} kg</el-descriptions-item>
          <el-descriptions-item label="初始件数">{{ data.batch.originQuantity }}</el-descriptions-item>
          <el-descriptions-item label="可用库存">{{ data.batch.availableWeightKg }} kg</el-descriptions-item>
          <el-descriptions-item label="审批锁定">{{ data.batch.lockedWeightKg }} kg</el-descriptions-item>
          <el-descriptions-item label="库位">{{ data.batch.warehouseLocation || '-' }}</el-descriptions-item>
        </el-descriptions>
      </el-card>

      <el-row :gutter="12" style="margin-top:14px">
        <el-col :span="12">
          <el-card header="上游来源（反向递归）">
            <el-table :data="data.upstream" size="small" border>
              <el-table-column prop="depth" label="层级" width="60" />
              <el-table-column prop="batchNo" label="来源批次" />
              <el-table-column prop="weightKg" label="重量(kg)" width="90" />
              <el-table-column prop="status" label="状态" width="110" />
            </el-table>
          </el-card>
        </el-col>
        <el-col :span="12">
          <el-card header="下游去向（正向递归）">
            <el-table :data="data.downstream" size="small" border>
              <el-table-column prop="depth" label="层级" width="60" />
              <el-table-column prop="batchNo" label="去向批次" />
              <el-table-column prop="weightKg" label="重量(kg)" width="90" />
              <el-table-column prop="status" label="状态" width="110" />
            </el-table>
          </el-card>
        </el-col>
      </el-row>

      <el-card header="不可篡改事件时间线（batch_event）" style="margin-top:14px">
        <el-timeline>
          <el-timeline-item v-for="e in data.events" :key="e.id" :timestamp="e.createdAt" placement="top">
            <b>{{ e.eventType }}</b> &nbsp; {{ e.actionDesc }}
            <div style="color:#64748b;font-size:12px;margin-top:4px">
              状态：{{ e.fromStatus || '—' }} → {{ e.toStatus }}；重量变化：{{ e.weightDelta }} kg；件数变化：{{ e.quantityDelta }}；关联单据：{{ e.relatedOrderNo || '—' }}
            </div>
          </el-timeline-item>
        </el-timeline>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive } from 'vue'
import api from '../api'

const batchNo = ref('')
const data = reactive({ batch: null, upstream: [], downstream: [], events: [] })

async function search() {
  if (!batchNo.value.trim()) return
  Object.assign(data, await api.get('/batches/trace/' + batchNo.value.trim()))
}
</script>
