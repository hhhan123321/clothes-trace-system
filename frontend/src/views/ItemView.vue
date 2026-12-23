<template>
  <div>
    <el-card style="margin-bottom:14px">
      <template #header><span>上传旧物信息（分类图片 + 详情 + 手选标签）</span></template>
      <el-form :model="form" label-width="90px" inline>
        <el-form-item label="旧物名称" required><el-input v-model="form.title" style="width:180px" /></el-form-item>
        <el-form-item label="分类">
          <el-select v-model="form.categoryId" style="width:130px" clearable>
            <el-option v-for="c in categories" :key="c.id" :label="c.categoryName" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="成色">
          <el-select v-model="form.gradeCode" style="width:120px">
            <el-option label="A 良好" value="A" /><el-option label="B 一般" value="B" /><el-option label="C 待定" value="C" />
          </el-select>
        </el-form-item>
        <el-form-item label="材质"><el-input v-model="form.material" style="width:120px" /></el-form-item>
        <el-form-item label="预估kg"><el-input-number v-model="form.estimatedWeightKg" :min="0" :step="0.5" style="width:120px" /></el-form-item>
        <el-form-item label="封面图片URL"><el-input v-model="form.coverUrl" style="width:200px" placeholder="可留空或填图片地址" /></el-form-item>
        <el-form-item label="更多图片"><el-input v-model="photoText" style="width:220px" placeholder="多个URL用逗号分隔" /></el-form-item>
        <el-form-item label="详情描述"><el-input v-model="form.description" style="width:240px" /></el-form-item>
      </el-form>
      <div style="margin:6px 0 12px 90px;display:flex;align-items:flex-start;gap:10px;flex-wrap:wrap">
        <span style="font-size:13px;color:#475569;line-height:32px">手动选择标签：</span>
        <el-checkbox-group v-model="form.tagIds">
          <el-checkbox v-for="t in tags" :key="t.id" :value="t.id" border size="small" style="margin:2px">
            {{ t.tagName }}
          </el-checkbox>
        </el-checkbox-group>
      </div>
      <div style="margin-left:90px"><el-button type="primary" @click="submit">保存旧物档案</el-button></div>
    </el-card>

    <el-card>
      <template #header>
        <span>旧物档案列表</span>
        <el-button size="small" style="float:right" @click="loadAll">刷新</el-button>
      </template>
      <el-table :data="items" border size="small">
        <el-table-column prop="id" label="ID" width="60" />
        <el-table-column label="图片" width="80">
          <template #default="{ row }">
            <el-image v-if="row.coverUrl" :src="row.coverUrl" style="width:48px;height:48px" fit="cover" />
            <span v-else style="color:#94a3b8">无图</span>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="旧物名称" width="150" />
        <el-table-column label="分类" width="90">
          <template #default="{ row }">{{ catName(row.categoryId) }}</template>
        </el-table-column>
        <el-table-column prop="gradeCode" label="成色" width="70" />
        <el-table-column prop="material" label="材质" width="90" />
        <el-table-column prop="estimatedWeightKg" label="预估kg" width="85" />
        <el-table-column label="标签" min-width="180">
          <template #default="{ row }">
            <el-tag v-for="t in tagsOf(row.id)" :key="t" size="small" style="margin-right:4px">{{ t }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }"><el-tag :type="row.status === 'AVAILABLE' ? 'success' : 'info'">{{ statusText(row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="showDetail(row)">详情</el-button>
            <el-button link type="warning" size="small" @click="offline(row)" v-if="row.status === 'AVAILABLE'">下架</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="detailVisible" title="旧物详情" width="520px">
      <div v-if="detail.item">
        <p><b>{{ detail.item.title }}</b> · {{ detail.item.description || '暂无描述' }}</p>
        <p style="font-size:13px;color:#64748b">
          分类：{{ catName(detail.item.categoryId) }} / 成色：{{ detail.item.gradeCode }} /
          材质：{{ detail.item.material || '未填' }} / 预估：{{ detail.item.estimatedWeightKg || 0 }} kg
        </p>
        <p>标签：
          <el-tag v-for="id in detail.tagIds" :key="id" size="small" style="margin-right:4px">{{ tagName(id) }}</el-tag>
        </p>
        <div style="display:flex;gap:8px;flex-wrap:wrap">
          <el-image v-for="(p, i) in detail.photos" :key="i" :src="p.photoUrl"
                    style="width:110px;height:90px" fit="cover" />
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import api from '../api'
import { ElMessage } from 'element-plus'

const categories = ref([])
const tags = ref([])
const items = ref([])
const detail = ref({})
const detailVisible = ref(false)
const photoText = ref('')
const form = reactive({
  title: '', categoryId: null, description: '', coverUrl: '', gradeCode: 'A',
  material: '', estimatedWeightKg: null, tagIds: []
})

const catName = id => categories.value.find(c => c.id === id)?.categoryName || '-'
const tagName = id => tags.value.find(t => t.id === id)?.tagName || ''
const tagsOf = itemId => {
  const ids = detailByItem.value[itemId] || []
  return ids.map(tagName)
}
const detailByItem = ref({})
const statusText = s => ({ AVAILABLE: '可预约', RESERVED: '已预约', RECYCLED: '已回收', OFFLINE: '已下架' }[s] || s)

async function loadAll() {
  const [c, t, it] = await Promise.all([api.get('/master/categories'), api.get('/tags'), api.get('/items')])
  categories.value = c; tags.value = t; items.value = it
  const details = await Promise.all(it.map(x => api.get(`/items/${x.id}`)))
  const m = {}
  it.forEach((x, i) => { m[x.id] = details[i].tagIds })
  detailByItem.value = m
}
async function submit() {
  if (!form.title) { ElMessage.warning('请填写旧物名称'); return }
  const payload = {
    ...form,
    photoUrls: photoText.value.split(/[,，\n]/).map(s => s.trim()).filter(Boolean)
  }
  await api.post('/items', payload)
  ElMessage.success('旧物档案已保存')
  Object.assign(form, { title: '', description: '', coverUrl: '', material: '', estimatedWeightKg: null, tagIds: [] })
  photoText.value = ''
  await loadAll()
}
async function showDetail(row) {
  detail.value = await api.get(`/items/${row.id}`)
  detailVisible.value = true
}
async function offline(row) {
  await api.put('/items/status', { itemId: row.id, status: 'OFFLINE' })
  ElMessage.success('已下架')
  await loadAll()
}
onMounted(loadAll)
</script>
