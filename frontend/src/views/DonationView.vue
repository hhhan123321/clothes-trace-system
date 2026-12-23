<template>
  <div>
    <el-tabs v-model="tab">
      <el-tab-pane label="捐赠申请与审批" name="requests">
        <el-card>
          <template #header>
            <div style="display:flex;justify-content:space-between">
              <span>受赠机构申请单</span>
              <el-button type="primary" @click="reqVisible=true">提交申请</el-button>
            </div>
          </template>
          <el-table :data="requests" size="small" border>
            <el-table-column prop="requestNo" label="申请单号" width="190" />
            <el-table-column prop="orgId" label="机构ID" width="80" />
            <el-table-column prop="requiredWeightKg" label="需求(kg)" width="95" />
            <el-table-column prop="requiredQuantity" label="件数" width="75" />
            <el-table-column prop="purpose" label="用途" min-width="150" />
            <el-table-column prop="status" label="状态" width="100" />
            <el-table-column label="操作" width="220">
              <template #default="{ row }">
                <template v-if="row.status==='PENDING'">
                  <el-button link type="primary" @click="openApprove(row)">审批锁定</el-button>
                  <el-button link type="danger" @click="reject(row)">驳回</el-button>
                </template>
                <el-button v-else-if="row.status==='APPROVED'" link type="primary" @click="openOutbound(row)">配发出库</el-button>
                <span v-else style="color:#94a3b8">—</span>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="出库与签收" name="outbounds">
        <el-card>
          <template #header>捐赠出库单</template>
          <el-table :data="outbounds" size="small" border>
            <el-table-column prop="outboundNo" label="出库单号" width="190" />
            <el-table-column prop="requestId" label="申请ID" width="85" />
            <el-table-column prop="orgId" label="机构ID" width="85" />
            <el-table-column prop="status" label="状态" width="100" :formatter="(r)=>({SHIPPED:'已出库',SIGNED:'已签收',DIFF:'签收有差异'}[r.status]||r.status)" />
            <el-table-column prop="shippedAt" label="出库时间" width="170" />
            <el-table-column label="操作">
              <template #default="{ row }">
                <el-button link @click="viewOutbound(row)">查看明细</el-button>
                <el-button v-if="row.status==='SHIPPED'" link type="primary" @click="openSign(row)">受赠签收</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="reqVisible" title="受赠机构提交捐赠申请" width="480px">
      <el-form :model="reqForm" label-width="100px">
        <el-form-item label="受赠机构">
          <el-select v-model="reqForm.orgId" style="width:100%">
            <el-option v-for="o in orgs" :key="o.id" :label="o.orgName" :value="o.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="期望品类">
          <el-select v-model="reqForm.categoryId" clearable style="width:100%">
            <el-option v-for="c in categories" :key="c.id" :label="c.categoryName" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="需求重量(kg)"><el-input-number v-model="reqForm.requiredWeightKg" :min="0.01" :precision="2" /></el-form-item>
        <el-form-item label="需求件数"><el-input-number v-model="reqForm.requiredQuantity" :min="1" /></el-form-item>
        <el-form-item label="用途"><el-input v-model="reqForm.purpose" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reqVisible=false">取消</el-button>
        <el-button type="primary" @click="submitRequest">提交</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="approveVisible" title="审批通过并锁定批次库存" width="620px">
      <div style="font-size:13px;margin-bottom:10px;color:#475569">
        申请 {{ currentReq?.requestNo }}：需求 {{ currentReq?.requiredWeightKg }} kg / {{ currentReq?.requiredQuantity }} 件
      </div>
      <el-table :data="availableBatches" size="small" border>
        <el-table-column prop="batchNo" label="可配发批次" width="200" />
        <el-table-column prop="categoryName" label="品类" width="90" />
        <el-table-column prop="gradeCode" label="成色" width="65" />
        <el-table-column prop="availableWeightKg" label="可用(kg)" width="90" />
        <el-table-column label="锁定重量(kg)" width="140">
          <template #default="{ row }">
            <el-input-number v-model="allocMap[row.batchId].weightKg" :min="0" :max="row.availableWeightKg" :precision="2" size="small" />
          </template>
        </el-table-column>
        <el-table-column label="锁定件数" width="120">
          <template #default="{ row }">
            <el-input-number v-model="allocMap[row.batchId].quantity" :min="0" :max="row.availableQuantity" size="small" />
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="approveVisible=false">取消</el-button>
        <el-button type="primary" @click="approve">确认审批并锁定</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="outboundVisible" title="按已锁定批次执行出库" width="680px">
      <div style="font-size:13px;margin-bottom:10px">申请单 {{ currentReq?.requestNo }}，从审批锁定的批次中扣减实物与锁定量。</div>
      <el-table :data="lockedBatches" size="small" border>
        <el-table-column prop="batchNo" label="批次号" width="200" />
        <el-table-column prop="categoryId" label="品类ID" width="80" />
        <el-table-column prop="lockedWeightKg" label="已锁定(kg)" width="100" />
        <el-table-column prop="lockedQuantity" label="锁定件数" width="95" />
        <el-table-column label="出库重量(kg)" width="140">
          <template #default="{ row }">
            <el-input-number v-model="outboundMap[row.id].weightKg" :min="0" :max="row.lockedWeightKg" :precision="2" size="small" />
          </template>
        </el-table-column>
        <el-table-column label="出库件数" width="120">
          <template #default="{ row }">
            <el-input-number v-model="outboundMap[row.id].quantity" :min="0" :max="row.lockedQuantity" size="small" />
          </template>
        </el-table-column>
      </el-table>
      <el-form :model="outboundForm" label-width="90px" style="margin-top:12px">
        <el-form-item label="备注"><el-input v-model="outboundForm.remark" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="outboundVisible=false">取消</el-button>
        <el-button type="primary" @click="submitOutbound">确认出库</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="signVisible" title="受赠机构签收确认" width="460px">
      <el-form :model="signForm" label-width="110px">
        <el-form-item label="实收重量(kg)"><el-input-number v-model="signForm.signedWeightKg" :min="0" :precision="2" /></el-form-item>
        <el-form-item label="实收件数"><el-input-number v-model="signForm.signedQuantity" :min="0" /></el-form-item>
        <el-form-item label="差异原因"><el-input v-model="signForm.diffReason" placeholder="实收与出库不一致时必填" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="signVisible=false">取消</el-button>
        <el-button type="primary" @click="submitSign">确认签收</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="detailVisible" title="出库单明细与签收单" width="650px">
      <el-descriptions :column="2" border size="small" v-if="detailData.outbound">
        <el-descriptions-item label="出库单号">{{ detailData.outbound.outboundNo }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ detailData.outbound.status }}</el-descriptions-item>
      </el-descriptions>
      <el-table :data="detailData.details" size="small" border style="margin-top:12px">
        <el-table-column prop="batchId" label="批次ID" width="90" />
        <el-table-column prop="weightKg" label="出库重量(kg)" />
        <el-table-column prop="quantity" label="出库件数" />
      </el-table>
      <div v-if="detailData.receipt && detailData.receipt.id" style="margin-top:12px;font-size:13px">
        签收：{{ detailData.receipt.signedWeightKg }} kg / {{ detailData.receipt.signedQuantity }} 件，
        差异：{{ detailData.receipt.diffReason || '无' }}
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import api from '../api'
import { ElMessage } from 'element-plus'

const tab = ref('requests')
const requests = ref([])
const outbounds = ref([])
const orgs = ref([])
const categories = ref([])
const availableBatches = ref([])
const lockedBatches = ref([])
const allocMap = reactive({})
const outboundMap = reactive({})
const currentReq = ref(null)

const reqVisible = ref(false)
const approveVisible = ref(false)
const outboundVisible = ref(false)
const signVisible = ref(false)
const detailVisible = ref(false)
const detailData = reactive({ outbound: null, details: [], receipt: null })

const reqForm = reactive({ orgId: null, categoryId: null, requiredWeightKg: 5, requiredQuantity: 10, purpose: '冬季御寒物资发放' })
const outboundForm = reactive({ remark: '' })
const signForm = reactive({ signedWeightKg: 0, signedQuantity: 0, diffReason: '' })

async function loadAll() {
  requests.value = (await api.get('/donation/requests')).records
  outbounds.value = (await api.get('/donation/outbounds')).records
  orgs.value = await api.get('/master/orgs')
  categories.value = await api.get('/master/categories')
}
async function submitRequest() {
  await api.post('/donation/requests', reqForm)
  ElMessage.success('申请提交成功')
  reqVisible.value = false
  await loadAll()
}
async function openApprove(row) {
  currentReq.value = row
  const res = await api.get('/batches', { params: { status: 'IN_STOCK', size: 100 } })
  availableBatches.value = res.records
  for (const b of availableBatches.value) {
    allocMap[b.id] = { batchId: b.id, weightKg: 0, quantity: 0 }
  }
  approveVisible.value = true
}
async function approve() {
  const allocations = Object.values(allocMap).filter(a => a.weightKg > 0 && a.quantity > 0)
  if (!allocations.length) return ElMessage.warning('请至少为一个批次填写锁定数量')
  await api.post(`/donation/requests/${currentReq.value.id}/approve`, allocations)
  ElMessage.success('审批通过，库存已锁定')
  approveVisible.value = false
  await loadAll()
}
async function reject(row) {
  await api.post(`/donation/requests/${row.id}/reject`, null, { params: { comment: '库存不足，暂缓配发' } })
  ElMessage.success('已驳回申请')
  await loadAll()
}
async function openOutbound(row) {
  currentReq.value = row
  outboundForm.remark = ''
  lockedBatches.value = await api.get(`/donation/requests/${row.id}/locked-batches`)
  for (const b of lockedBatches.value) {
    outboundMap[b.id] = { batchId: b.id, weightKg: b.lockedWeightKg, quantity: b.lockedQuantity }
  }
  outboundVisible.value = true
}
async function submitOutbound() {
  const allocations = Object.values(outboundMap).filter(a => a.weightKg > 0 && a.quantity > 0)
  if (!allocations.length) return ElMessage.warning('请至少为一个锁定批次填写出库数量')
  await api.post('/donation/outbounds', {
    requestId: currentReq.value.id,
    orgId: currentReq.value.orgId,
    remark: outboundForm.remark,
    allocations
  })
  ElMessage.success('出库完成')
  outboundVisible.value = false
  await loadAll()
}
function openSign(row) {
  signForm.signedWeightKg = 0
  signForm.signedQuantity = 0
  signForm.diffReason = ''
  signVisible.value = true
  currentReq.value = row
}
async function submitSign() {
  await api.post(`/donation/outbounds/${currentReq.value.id}/sign`, signForm)
  ElMessage.success('签收确认完成')
  signVisible.value = false
  await loadAll()
}
async function viewOutbound(row) {
  Object.assign(detailData, await api.get(`/donation/outbounds/${row.id}/detail`))
  detailVisible.value = true
}
onMounted(loadAll)
</script>
