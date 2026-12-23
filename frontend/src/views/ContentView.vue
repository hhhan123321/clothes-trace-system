<template>
  <div>
    <el-tabs v-model="tab">
      <el-tab-pane label="环保资讯信息管理" name="news">
        <el-card>
          <div style="display:flex;gap:10px;margin-bottom:12px">
            <el-select v-model="newsFilter" placeholder="资讯分类" style="width:150px" clearable>
              <el-option v-for="c in newsCategories" :key="c.id" :label="c.categoryName" :value="c.id" />
            </el-select>
            <el-button type="primary" @click="loadAll">查询</el-button>
            <el-button type="success" style="margin-left:auto" @click="newsVisible = true">发布资讯</el-button>
          </div>
          <el-table :data="news" border size="small">
            <el-table-column prop="id" label="ID" width="60" />
            <el-table-column prop="title" label="标题" min-width="200" />
            <el-table-column label="分类" width="100">
              <template #default="{ row }">{{ newsCatName(row.categoryId) }}</template>
            </el-table-column>
            <el-table-column prop="summary" label="摘要" min-width="180" show-overflow-tooltip />
            <el-table-column label="状态" width="90">
              <template #default="{ row }"><el-tag :type="row.status === 'PUBLISHED' ? 'success' : 'info'">{{ row.status }}</el-tag></template>
            </el-table-column>
            <el-table-column prop="publishedAt" label="发布时间" width="155" />
            <el-table-column label="操作" width="110" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="toggleNews(row)">
                  {{ row.status === 'PUBLISHED' ? '下架' : '发布' }}
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="旧物改造论坛管理" name="forum">
        <el-card>
          <div style="display:flex;gap:10px;margin-bottom:12px">
            <span style="font-size:13px;line-height:32px">社区交流：发帖、评论、点赞与版主管理</span>
            <el-button type="success" style="margin-left:auto" @click="postVisible = true">发布新帖</el-button>
          </div>
          <el-table :data="posts" border size="small">
            <el-table-column prop="id" label="ID" width="60" />
            <el-table-column prop="title" label="帖子标题" min-width="220" />
            <el-table-column prop="topic" label="话题" width="110" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="row.status === 'PUBLISHED' ? 'success' : 'info'">{{ row.status }}</el-tag>
                <el-tag v-if="row.topFlag === 1" type="warning" size="small" style="margin-left:4px">置顶</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="createdAt" label="发布时间" width="155" />
            <el-table-column label="操作" width="210" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" @click="openComments(row)">评论</el-button>
                <el-button link type="warning" size="small" @click="likePost(row)">点赞</el-button>
                <el-button link size="small" @click="toggleTop(row)">{{ row.topFlag === 1 ? '取消置顶' : '置顶' }}</el-button>
                <el-button link type="danger" size="small" @click="offlinePost(row)">下架</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="newsVisible" title="发布环保资讯" width="520px">
      <el-form :model="newsForm" label-width="90px">
        <el-form-item label="标题" required><el-input v-model="newsForm.title" /></el-form-item>
        <el-form-item label="分类">
          <el-select v-model="newsForm.categoryId" style="width:100%">
            <el-option v-for="c in newsCategories" :key="c.id" :label="c.categoryName" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="封面URL"><el-input v-model="newsForm.coverUrl" /></el-form-item>
        <el-form-item label="摘要"><el-input v-model="newsForm.summary" /></el-form-item>
        <el-form-item label="正文" required><el-input v-model="newsForm.content" type="textarea" :rows="5" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="newsVisible = false">取消</el-button>
        <el-button type="primary" @click="submitNews">发布</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="postVisible" title="发布旧物改造帖子" width="520px">
      <el-form :model="postForm" label-width="90px">
        <el-form-item label="标题" required><el-input v-model="postForm.title" /></el-form-item>
        <el-form-item label="话题">
          <el-select v-model="postForm.topic" style="width:100%">
            <el-option label="旧物改造" value="旧物改造" /><el-option label="手工教程" value="手工教程" />
            <el-option label="经验分享" value="经验分享" />
          </el-select>
        </el-form-item>
        <el-form-item label="封面URL"><el-input v-model="postForm.coverUrl" /></el-form-item>
        <el-form-item label="正文" required><el-input v-model="postForm.content" type="textarea" :rows="5" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="postVisible = false">取消</el-button>
        <el-button type="primary" @click="submitPost">发布</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="commentVisible" title="帖子详情与评论" width="560px">
      <div v-if="currentPost">
        <h3 style="margin:0 0 8px">{{ currentPost.title }}</h3>
        <p style="font-size:13px;color:#475569;white-space:pre-wrap">{{ currentPost.content }}</p>
        <el-divider />
        <div v-for="c in comments" :key="c.id" style="margin-bottom:8px;font-size:13px">
          <b>#{{ c.id }}</b> {{ c.content }}
          <span style="color:#94a3b8;margin-left:8px">{{ c.createdAt }}</span>
        </div>
        <div style="display:flex;gap:8px;margin-top:12px">
          <el-input v-model="commentText" placeholder="写下你的评论..." />
          <el-button type="primary" @click="submitComment">发表</el-button>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import api from '../api'
import { ElMessage } from 'element-plus'

const tab = ref('news')
const newsCategories = ref([])
const news = ref([])
const posts = ref([])
const newsFilter = ref(null)
const newsVisible = ref(false)
const postVisible = ref(false)
const commentVisible = ref(false)
const comments = ref([])
const currentPost = ref(null)
const commentText = ref('')
const newsForm = reactive({ title: '', categoryId: null, coverUrl: '', summary: '', content: '' })
const postForm = reactive({ title: '', content: '', coverUrl: '', topic: '旧物改造' })

const newsCatName = id => newsCategories.value.find(c => c.id === id)?.categoryName || '-'
async function loadAll() {
  const [cats, n, p] = await Promise.all([
    api.get('/news/categories'),
    api.get('/news', { params: { categoryId: newsFilter.value || undefined } }),
    api.get('/forum/posts')
  ])
  newsCategories.value = cats; news.value = n; posts.value = p
  if (!newsForm.categoryId && cats.length) newsForm.categoryId = cats[0].id
}
async function submitNews() {
  await api.post('/news', { ...newsForm, status: 'PUBLISHED' })
  ElMessage.success('资讯已发布')
  newsVisible.value = false
  Object.assign(newsForm, { title: '', coverUrl: '', summary: '', content: '' })
  await loadAll()
}
async function toggleNews(row) {
  await api.put(`/news/${row.id}/status`, null, { params: { status: row.status === 'PUBLISHED' ? 'OFFLINE' : 'PUBLISHED' } })
  await loadAll()
}
async function submitPost() {
  await api.post('/forum/posts', postForm)
  ElMessage.success('帖子已发布')
  postVisible.value = false
  Object.assign(postForm, { title: '', content: '', coverUrl: '' })
  await loadAll()
}
async function openComments(row) {
  currentPost.value = row
  comments.value = await api.get(`/forum/posts/${row.id}/comments`)
  commentText.value = ''
  commentVisible.value = true
}
async function submitComment() {
  await api.post('/forum/comments', { postId: currentPost.value.id, content: commentText.value })
  comments.value = await api.get(`/forum/posts/${currentPost.value.id}/comments`)
  commentText.value = ''
}
async function likePost(row) {
  const res = await api.post(`/forum/posts/${row.id}/like`)
  ElMessage.success(res.liked ? `已点赞，共 ${res.likeCount} 赞` : `已取消点赞，共 ${res.likeCount} 赞`)
}
async function toggleTop(row) {
  await api.put(`/forum/posts/${row.id}/status`, null, { params: { topFlag: row.topFlag === 1 ? 0 : 1 } })
  await loadAll()
}
async function offlinePost(row) {
  await api.put(`/forum/posts/${row.id}/status`, null, { params: { status: 'OFFLINE' } })
  ElMessage.success('帖子已下架')
  await loadAll()
}
onMounted(loadAll)
</script>
