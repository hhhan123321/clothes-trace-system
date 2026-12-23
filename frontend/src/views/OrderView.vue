<template>
  <div>
    <el-tabs v-model="tab">
      <el-tab-pane label="在线预约（自动生成工单）" name="appoint">
        <el-card>
          <el-form :model="apt" label-width="100px" style="max-width:720px">
            <el-form-item label="选择旧物" required>
              <el-checkbox-group v-model="apt.itemIds">
                <el-checkbox v-for="it in availableItems" :key="it.id" :value="it.id" border style="margin:3px">
                  #{{ it.id }} {{ it.title }}（{{ it.material || '未标材质' }} / {{ it.gradeCode }}）
                </el-checkbox>
              </el-checkbox-group>
              <div v-if="!availableItems.length" style="font-size:12px;color:#94a3b8">
                暂无可预约旧物，请先在「旧物信息管理」上传并保存档案
              </div>
            </el-form-item>
            <el-form-item label="期望上门时间" required>
              <el-date-picker v-model="apt.appointmentTime" type="datetime" value-format="YYYY-MM-DD HH:mm"
                              placeholder="选择日期时间" style="width:240px" />
            </el-form-item>
            <el-form-item label="上门地址" required><el-input v-model="apt.address" /></el-form-item>
            <el-form-item label="联系人" required><el-input v-model="apt.contactPerson" style="width:180px" /></el-form-item>
            <el-form-item label="联系电话"><el-input v-model="apt.contactPhone" style="width:180px" /></el-form-item>
            <el-form-item label="备注"><el-input v-model="apt.remark" type="textarea" :rows="2" /></el-form-item>
            <el-form-item><el-button type="primary" @click="submitApt">提交预约并生成工单</el-button></el-form-item>
          </el-form>
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="回收工单 · 人工分配 · 上门回收与评价" name="orders">
        <el-card>
          <div style="display:flex;gap:10px;margin-bottom:12px">
            <el-select v-model="filterStatus" placeholder="工单状态" style="width:170px" clearable>
              <el-option label="待分配" value="PENDING_ASSIGN" /><el-option label="已指派" value="ASSIGNED" />
              <el-option label="上门中" value="IN_SERVICE" /><el-option label="已完成" value="COMPLETED" />
              <el-option label="已取消" value="CANCELLED" />
            </el-select>
            <el-button type="primary" @click="loadOrders">查询</el-button>
          </div>
          <el-table :data="orders" border size="small">
            <el-table-column prop="workOrderNo" label="工单号" width="160" />
            <el-table-column prop="appointmentTime" label="期望时间" width="155" />
            <el-table-column prop="address" label="上门地址" min-width="180" show-overflow-tooltip />
            <el-table-column prop="contactPerson" label="联系人" width="100" />
            <el-table-column prop="routeOrder" label="服务顺序" width="85" />
            <el-table-column label="回收员" width="110">
              <template #default="{ row }">{{ courierName(row.courierUserId) }}</template>
            </el-table-column>
            <el-table-column label="状态" width="100">
              <template #default="{ row }"><el-tag :type="statusType(row.status)">{{ statusText(row.status) }}</el-tag></template>
            </el-table-column>
            <el-table-column label="操作" width="240" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openAssign(row)"
                           v-if="row.status === 'PENDING_ASSIGN' || row.status === 'ASSIGNED'">指派</el-button>
                <el-button link type="warning" size="small" @click="startOrder(row)"
                           v-if="row.status === 'ASSIGNED'">开始上门</el-button>
                <el-button link type="success" size="small" @click="openComplete(row)"
                           v-if="row.status === 'ASSIGNED' || row.status === 'IN_SERVICE'">实收建批</el-button>
                <el-button link type="primary" size="small" @click="openReview(row)"
                           v-if="row.status === 'COMPLETED'">评价</el-button>
                <el-button link size="small" @click="showDetail(row)">详情</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="预约记录" name="appointments">
        <el-card>
          <el-table :data="appointments" border size="small">
            <el-table-column prop="appointmentNo" label="预约单号" width="160" />
            <el-table-column prop="appointmentTime" label="期望上门时间" width="160" />
            <el-table-column prop="address" label="地址" min-width="200" />
            <el-table-column prop="contactPerson" label="联系人" width="100" />
            <el-table-column prop="contactPhone" label="电话" width="130" />
            <el-table-column prop="status" label="状态" width="100" />
          </el-table>
        </el-card>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="assignVisible" title="人工指派回收员与服务顺序" width="440px">
      <el-form :model="assignForm" label-width="100px">
        <el-form-item label="工单"><span>{{ current?.workOrderNo }}</span></el-form-item>
        <el-form-item label="回收员">
          <el-select v-model="assignForm.courierUserId" style="width:100%">
            <el-option v-for="c in couriers" :key="c.id" :label="c.realName + ' (' + c.username + ')'" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="服务顺序"><el-input-number v-model="assignForm.routeOrder" :min="1" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="assignForm.remark" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="assignVisible = false">取消</el-button>
        <el-button type="primary" @click="submitAssign">确认指派</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="completeVisible" title="上门实收登记（自动生成回收批次）" width="460px">
      <div style="font-size:12px;color:#64748b;margin-bottom:10px">工单 {{ current?.workOrderNo }}，实收后将在同一事务内创建回收批次并写入事件日志。</div>
      <el-form :model="completeForm" label-width="100px">
        <el-form-item label="实收重量kg" required><el-input-number v-model="completeForm.actualWeightKg" :min="0.1" :step="0.5" /></el-form-item>
        <el-form-item label="实收件数" required><el-input-number v-model="completeForm.actualQuantity" :min="1" /></el-form-item>
        <el-form-item label="现场凭证URL"><el-input v-model="completeForm.photoUrl" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="completeForm.remark" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="completeVisible = false">取消</el-button>
        <el-button type="success" @click="submitComplete">完成上门并建批</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="reviewVisible" title="上门服务评价" width="420px">
      <el-form :model="reviewForm" label-width="90px">
        <el-form-item label="评分">
          <el-rate v-model="reviewForm.rating" show-score />
        </el-form-item>
        <el-form-item label="评价内容"><el-input v-model="reviewForm.comment" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reviewVisible = false">取消</el-button>
        <el-button type="primary" @click="submitReview">提交评价</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="detailVisible" title="工单全链路详情" width="560px">
      <div v-if="detail.workOrder">
        <p><b>{{ detail.workOrder.workOrderNo }}</b> · {{ statusText(detail.workOrder.status) }} ·
          地址：{{ detail.workOrder.address }} · 联系人：{{ detail.workOrder.contactPerson }}</p>
        <p style="font-size:13px">派单历史：
          <el-tag v-for="d in detail.dispatches" :key="d.id" size="small" style="margin-right:6px">
            #{{ d.routeOrder }} {{ courierName(d.courierUserId) }} ({{ d.status }})
          </el-tag>
        </p>
        <p v-if="detail.service" style="font-size:13px">
          上门实收：{{ detail.service.actualWeightKg }} kg / {{ detail.service.actualQuantity }} 件 ·
          {{ detail.service.completedAt }}
        </p>
        <p v-if="detail.review" style="font-size:13px">用户评价：{{ detail.review.rating }} 星 · {{ detail.review.comment }}</p>
        <p v-if="detail.batch" style="font-size:13px">
          生成批次：<el-tag type="success">{{ detail.batch.batchNo }}</el-tag> · 状态 {{ detail.batch.status }}
        </p>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import api from '../api'
import { ElMessage } from 'element-plus'

const tab = ref('appoint')
const apt = reactive({ itemIds: [], appointmentTime: '', address: '', contactPerson: '', contactPhone: '', remark: '' })
const availableItems = ref([])
const orders = ref([])
const appointments = ref([])
const couriers = ref([])
const filterStatus = ref('')
const current = ref(null)
const assignVisible = ref(false)
const completeVisible = ref(false)
const reviewVisible = ref(false)
const detailVisible = ref(false)
const detail = ref({})
const assignForm = reactive({ courierUserId: null, routeOrder: 1, remark: '' })
const completeForm = reactive({ actualWeightKg: 1, actualQuantity: 1, photoUrl: '', remark: '' })
const reviewForm = reactive({ rating: 5, comment: '' })

const courierName = id => couriers.value.find(c => c.id === id)?.realName || (id ? '#' + id : '-')
const statusText = s => ({ PENDING_ASSIGN: '待分配', ASSIGNED: '已指派', IN_SERVICE: '上门中', COMPLETED: '已完成', CANCELLED: '已取消', CONVERTED: '已转工单' }[s] || s)
const statusType = s => ({ PENDING_ASSIGN: 'warning', ASSIGNED: 'primary', IN_SERVICE: 'warning', COMPLETED: 'success' }[s] || 'info')

async function loadAll() {
  const [items, ord, aps, cs] = await Promise.all([
    api.get('/items', { params: { status: 'AVAILABLE' } }),
    api.get('/work-orders', { params: { status: filterStatus.value || undefined } }),
    api.get('/appointments'),
    api.get('/work-orders/couriers')
  ])
  availableItems.value = items; orders.value = ord; appointments.value = aps; couriers.value = cs
}
async function submitApt() {
  if (!apt.itemIds.length || !apt.appointmentTime || !apt.address) {
    ElMessage.warning('请选择旧物、上门时间与地址'); return
  }
  await api.post('/appointments', apt)
  ElMessage.success('预约成功，系统已自动生成工单')
  Object.assign(apt, { itemIds: [], appointmentTime: '', address: '', contactPerson: '', contactPhone: '', remark: '' })
  await loadAll()
}
function openAssign(row) {
  current.value = row
  assignForm.courierUserId = couriers.value[0]?.id || null
  assignForm.routeOrder = row.routeOrder || 1
  assignForm.remark = ''
  assignVisible.value = true
}
async function submitAssign() {
  await api.post('/work-orders/assign', { orderId: current.value.id, ...assignForm })
  ElMessage.success('指派成功，已写入派单记录')
  assignVisible.value = false
  await loadAll()
}
async function startOrder(row) {
  await api.post(`/work-orders/${row.id}/start`)
  ElMessage.success('已开始上门服务')
  await loadAll()
}
function openComplete(row) {
  current.value = row
  Object.assign(completeForm, { actualWeightKg: 1, actualQuantity: 1, photoUrl: '', remark: '' })
  completeVisible.value = true
}
async function submitComplete() {
  const batch = await api.post(`/work-orders/${current.value.id}/complete`, completeForm)
  ElMessage.success('上门完成，已自动生成批次 ' + batch.batchNo)
  completeVisible.value = false
  await loadAll()
}
function openReview(row) {
  current.value = row
  Object.assign(reviewForm, { rating: 5, comment: '' })
  reviewVisible.value = true
}
async function submitReview() {
  await api.post(`/work-orders/${current.value.id}/review`, reviewForm)
  ElMessage.success('评价已提交')
  reviewVisible.value = false
  await loadAll()
}
async function showDetail(row) {
  detail.value = await api.get(`/work-orders/${row.id}/detail`)
  detailVisible.value = true
}
onMounted(loadAll)
</script>
