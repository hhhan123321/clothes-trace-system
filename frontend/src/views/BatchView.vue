<template>
  <div>
    <el-row :gutter="12" style="margin-bottom:16px">
      <el-col :span="4"><el-card><div class="stat-title">回收批次</div><div class="stat-val">{{ overview.recoveryBatchCount ?? 0 }}</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="stat-title">累计回收(kg)</div><div class="stat-val">{{ overview.recoveryWeightKg ?? 0 }}</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="stat-title">在库批次</div><div class="stat-val">{{ overview.inStockBatchCount ?? 0 }}</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="stat-title">可捐赠(kg)</div><div class="stat-val">{{ overview.inStockWeightKg ?? 0 }}</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="stat-title">已捐赠(kg)</div><div class="stat-val">{{ overview.donatedWeightKg ?? 0 }}</div></el-card></el-col>
      <el-col :span="4"><el-card><div class="stat-title">待审申请</div><div class="stat-val">{{ overview.pendingRequestCount ?? 0 }}</div></el-card></el-col>
    </el-row>

    <el-card>
      <template #header>
        <div style="display:flex;justify-content:space-between;align-items:center">
          <span>批次台账与作业流转</span>
          <div>
            <el-select v-model="query.status" placeholder="状态筛选" clearable style="width:160px;margin-right:8px">
              <el-option v-for="(label, key) in statusMap" :key="key" :label="label" :value="key" />
            </el-select>
            <el-input v-model="query.keyword" placeholder="批次号" clearable style="width:200px;margin-right:8px" />
            <el-button @click="loadBatches">查询</el-button>
            <el-button type="primary" @click="recoveryVisible = true">回收登记</el-button>
          </div>
        </div>
      </template>
      <el-table :data="batches" v-loading="loading" size="small" border>
        <el-table-column prop="batchNo" label="批次号" width="210" />
        <el-table-column prop="batchType" label="类型" width="80" :formatter="(r)=>['','回收','分拣','合并'][r.batchType]" />
        <el-table-column prop="status" label="状态" width="115" :formatter="(r)=>statusMap[r.status] || r.status" />
        <el-table-column prop="categoryId" label="品类ID" width="85" />
        <el-table-column prop="gradeCode" label="成色" width="70" />
        <el-table-column prop="weightKg" label="在管重量(kg)" width="115" />
        <el-table-column prop="quantity" label="件数" width="75" />
        <el-table-column prop="availableWeightKg" label="可用(kg)" width="95" />
        <el-table-column prop="lockedWeightKg" label="锁定(kg)" width="95" />
        <el-table-column label="操作" min-width="280">
          <template #default="{ row }">
            <el-button link type="primary" @click="openTrace(row.batchNo)">溯源</el-button>
            <el-button v-if="row.status==='CREATED'" link type="primary" @click="move(row,'TRANSIT','IN_TRANSIT','清运装车')">清运</el-button>
            <el-button v-if="row.status==='IN_TRANSIT'" link type="primary" @click="move(row,'ARRIVE','ARRIVED','到仓待分拣')">到仓</el-button>
            <el-button v-if="row.status==='ARRIVED'" link type="primary" @click="openSplit(row)">分拣拆批</el-button>
            <el-button v-if="row.status==='SORTED'" link type="primary" @click="sterilize(row)">消杀</el-button>
            <el-button v-if="row.status==='STERILIZED'" link type="primary" @click="move(row,'STOCK_IN','IN_STOCK','消杀合格入库')">入库</el-button>
            <el-button v-if="row.status==='IN_STOCK'" link type="danger" @click="scrap(row)">报废</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination style="margin-top:12px;justify-content:flex-end" layout="total,prev,pager,next"
                     :total="total" v-model:current-page="query.current" :page-size="20" @current-change="loadBatches" />
    </el-card>

    <el-dialog v-model="recoveryVisible" title="回收登记" width="520px">
      <el-form :model="recoveryForm" label-width="100px">
        <el-form-item label="回收点">
          <el-select v-model="recoveryForm.pointId" clearable placeholder="回收箱清运时必选">
            <el-option v-for="p in points" :key="p.id" :label="p.pointName + ' (' + p.pointCode + ')'" :value="p.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="实名捐赠人"><el-input v-model="recoveryForm.donorName" placeholder="现场实名捐赠时填写，将自动生成感谢信" /></el-form-item>
        <el-form-item label="联系方式"><el-input v-model="recoveryForm.donorPhone" /></el-form-item>
        <el-form-item label="重量(kg)"><el-input-number v-model="recoveryForm.weightKg" :min="0.01" :precision="2" /></el-form-item>
        <el-form-item label="件数"><el-input-number v-model="recoveryForm.quantity" :min="1" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="recoveryForm.remark" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="recoveryVisible=false">取消</el-button>
        <el-button type="primary" @click="submitRecovery">提交登记</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="splitVisible" title="分拣拆批（守恒校验）" width="760px">
      <div style="margin-bottom:10px;font-size:13px;color:#475569">
        父批次：{{ splitParent?.batchNo }}，在管 {{ splitParent?.weightKg }} kg / {{ splitParent?.quantity }} 件
      </div>
      <el-table :data="splitForm.children" size="small" border>
        <el-table-column label="品类" width="140">
          <template #default="{ row }">
            <el-select v-model="row.categoryId" size="small">
              <el-option v-for="c in categories" :key="c.id" :label="c.categoryName" :value="c.id" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="成色" width="100">
          <template #default="{ row }">
            <el-select v-model="row.gradeCode" size="small">
              <el-option label="A" value="A" /><el-option label="B" value="B" /><el-option label="C" value="C" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="重量(kg)" width="130">
          <template #default="{ row }"><el-input-number v-model="row.weightKg" :min="0.01" :precision="2" size="small" /></template>
        </el-table-column>
        <el-table-column label="件数" width="110">
          <template #default="{ row }"><el-input-number v-model="row.quantity" :min="1" size="small" /></template>
        </el-table-column>
        <el-table-column width="70">
          <template #default="{ $index }"><el-button link type="danger" @click="splitForm.children.splice($index,1)">删</el-button></template>
        </el-table-column>
      </el-table>
      <div style="margin-top:10px">
        <el-button size="small" @click="addSplitLine">增加子批次</el-button>
        <span style="margin-left:16px">损耗重量(kg)：</span>
        <el-input-number v-model="splitForm.scrapWeightKg" :min="0" :precision="2" size="small" />
        <span style="margin-left:12px">损耗件数：</span>
        <el-input-number v-model="splitForm.scrapQuantity" :min="0" size="small" />
        <span style="margin-left:12px">原因：</span>
        <el-input v-model="splitForm.lossReason" size="small" style="width:180px" placeholder="有损耗时必填" />
      </div>
      <div style="margin-top:10px;font-size:13px" :style="{color: splitBalanced ? '#16a34a' : '#dc2626'}">
        {{ splitSummary }}
      </div>
      <template #footer>
        <el-button @click="splitVisible=false">取消</el-button>
        <el-button type="primary" :disabled="!splitBalanced" @click="submitSplit">提交拆批</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="traceVisible" title="批次溯源详情" width="820px">
      <div v-if="traceData.batch">
        <el-descriptions :column="3" border size="small" style="margin-bottom:12px">
          <el-descriptions-item label="批次号">{{ traceData.batch.batchNo }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ statusMap[traceData.batch.status] }}</el-descriptions-item>
          <el-descriptions-item label="在管重量">{{ traceData.batch.weightKg }} kg</el-descriptions-item>
          <el-descriptions-item label="初始重量">{{ traceData.batch.originWeightKg }} kg</el-descriptions-item>
          <el-descriptions-item label="初始件数">{{ traceData.batch.originQuantity }}</el-descriptions-item>
          <el-descriptions-item label="可用/锁定">{{ traceData.batch.availableWeightKg }} / {{ traceData.batch.lockedWeightKg }} kg</el-descriptions-item>
        </el-descriptions>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-card header="上游来源（反向溯源）" size="small">
              <el-table :data="traceData.upstream" size="small">
                <el-table-column prop="batchNo" label="批次号" />
                <el-table-column prop="weightKg" label="重量" />
                <el-table-column prop="status" label="状态" />
              </el-table>
            </el-card>
          </el-col>
          <el-col :span="12">
            <el-card header="下游去向（正向溯源）" size="small">
              <el-table :data="traceData.downstream" size="small">
                <el-table-column prop="batchNo" label="批次号" />
                <el-table-column prop="weightKg" label="重量" />
                <el-table-column prop="status" label="状态" />
              </el-table>
            </el-card>
          </el-col>
        </el-row>
        <el-card header="批次事件时间线" size="small" style="margin-top:12px">
          <el-timeline>
            <el-timeline-item v-for="e in traceData.events" :key="e.id" :timestamp="e.createdAt" placement="top">
              {{ e.eventType }}：{{ e.actionDesc }}（{{ e.fromStatus || '无' }} → {{ e.toStatus }}，Δ{{ e.weightDelta }}kg）
            </el-timeline-item>
          </el-timeline>
        </el-card>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import api from '../api'
import { ElMessage } from 'element-plus'

const statusMap = {
  CREATED: '已登记', IN_TRANSIT: '清运在途', ARRIVED: '待分拣', SORTED: '待消杀',
  STERILIZED: '待入库', IN_STOCK: '可捐赠库存', ALLOCATED: '已配发出库',
  DONATED: '已签收', SCRAPPED: '已报废', EXCEPTION: '异常挂起', CLOSED: '已归档', CANCELLED: '已作废'
}
const overview = ref({})
const batches = ref([])
const total = ref(0)
const loading = ref(false)
const query = reactive({ current: 1, size: 20, status: '', keyword: '' })
const points = ref([])
const categories = ref([])

const recoveryVisible = ref(false)
const recoveryForm = reactive({ pointId: null, donorName: '', donorPhone: '', weightKg: 10, quantity: 20, remark: '' })

const splitVisible = ref(false)
const splitParent = ref(null)
const splitForm = reactive({ parentBatchId: null, children: [], scrapWeightKg: 0, scrapQuantity: 0, lossReason: '' })
const traceVisible = ref(false)
const traceData = reactive({ batch: null, upstream: [], downstream: [], events: [] })

const splitSummary = computed(() => {
  const w = splitForm.children.reduce((s, c) => s + Number(c.weightKg || 0), 0) + Number(splitForm.scrapWeightKg || 0)
  const q = splitForm.children.reduce((s, c) => s + Number(c.quantity || 0), 0) + Number(splitForm.scrapQuantity || 0)
  return `守恒校验：子批次 ${w} kg / ${q} 件  vs  父批次 ${splitParent.value?.weightKg} kg / ${splitParent.value?.quantity} 件`
})
const splitBalanced = computed(() => {
  if (!splitParent.value || splitForm.children.length === 0) return false
  const w = splitForm.children.reduce((s, c) => s + Number(c.weightKg || 0), 0) + Number(splitForm.scrapWeightKg || 0)
  const q = splitForm.children.reduce((s, c) => s + Number(c.quantity || 0), 0) + Number(splitForm.scrapQuantity || 0)
  const loss = Number(splitForm.scrapWeightKg) > 0 || Number(splitForm.scrapQuantity) > 0
  return Math.abs(w - Number(splitParent.value.weightKg)) < 0.001 && q === splitParent.value.quantity && (!loss || !!splitForm.lossReason)
})

async function loadBatches() {
  loading.value = true
  try {
    const data = await api.get('/batches', { params: query })
    batches.value = data.records
    total.value = data.total
  } finally { loading.value = false }
}
async function loadBase() {
  overview.value = await api.get('/overview')
  points.value = await api.get('/master/points')
  categories.value = await api.get('/master/categories')
}
async function submitRecovery() {
  await api.post('/batches/recovery', recoveryForm)
  ElMessage.success('回收批次登记成功')
  recoveryVisible.value = false
  Object.assign(recoveryForm, { donorName: '', donorPhone: '', remark: '' })
  await Promise.all([loadBatches(), loadBase()])
}
async function move(row, eventType, toStatus, desc) {
  await api.post('/batches/transition', { batchId: row.id, eventType, toStatus, actionDesc: desc })
  ElMessage.success('状态已更新为 ' + statusMap[toStatus])
  await Promise.all([loadBatches(), loadBase()])
}
function openSplit(row) {
  splitParent.value = row
  splitForm.parentBatchId = row.id
  splitForm.children = [{ categoryId: categories.value[0]?.id, gradeCode: 'A', weightKg: row.weightKg, quantity: row.quantity }]
  splitForm.scrapWeightKg = 0
  splitForm.scrapQuantity = 0
  splitForm.lossReason = ''
  splitVisible.value = true
}
function addSplitLine() {
  splitForm.children.push({ categoryId: categories.value[0]?.id, gradeCode: 'A', weightKg: 0, quantity: 1 })
}
async function submitSplit() {
  await api.post('/batches/split', {
    parentBatchId: splitForm.parentBatchId,
    children: splitForm.children,
    scrapWeightKg: splitForm.scrapWeightKg,
    scrapQuantity: splitForm.scrapQuantity,
    lossReason: splitForm.lossReason
  })
  ElMessage.success('分拣拆批完成，血缘与守恒校验通过')
  splitVisible.value = false
  await Promise.all([loadBatches(), loadBase()])
}
async function sterilize(row) {
  await api.post('/batches/sterilize', null, { params: { batchId: row.id, methodCode: 'STEAM', qualified: true } })
  ElMessage.success('消杀合格登记完成')
  await Promise.all([loadBatches(), loadBase()])
}
async function scrap(row) {
  await api.post('/batches/scrap', null, { params: { batchId: row.id, reasonCode: 'DAMAGED', disposalMethod: '再生资源化' } })
  ElMessage.success('报废处理登记完成')
  await Promise.all([loadBatches(), loadBase()])
}
async function openTrace(batchNo) {
  Object.assign(traceData, await api.get('/batches/trace/' + batchNo))
  traceVisible.value = true
}
onMounted(() => { loadBatches(); loadBase() })
</script>

<style scoped>
.stat-title { color:#64748b; font-size:12px; }
.stat-val { font-size:22px; font-weight:600; margin-top:6px; }
</style>
