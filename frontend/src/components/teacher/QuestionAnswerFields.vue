<template>
  <div class="answer-fields">
    <el-form-item label="参考答案">
      <div class="reference-answer">
        <el-input v-model="answer.referenceAnswer" type="textarea" :rows="2" maxlength="8000" placeholder="完整、规范的文字答案；也可以只上传答案图片" />
        <span class="answer-tip">文字答案和图片至少填写一项；图片不做 OCR 识别。</span>
      </div>
    </el-form-item>
    <el-form-item label="答案图片">
      <div class="answer-image-editor">
        <input ref="fileInput" class="file-input" type="file" accept="image/jpeg,image/png,image/webp" capture="environment" @change="uploadImage" />
        <el-button :loading="uploading" @click="fileInput?.click()">{{ answer.answerImage ? '重新拍照 / 选择图片' : '拍照 / 上传答案图片' }}</el-button>
        <el-button v-if="answer.answerImage" type="danger" plain @click="answer.answerImage = ''">移除图片</el-button>
        <span class="answer-tip">JPEG、PNG、WebP，最大 8 MB，保存到本系统服务器。</span>
        <el-image v-if="answer.answerImage" class="answer-preview" :src="answer.answerImage" :preview-src-list="[answer.answerImage]" fit="contain" preview-teleported />
      </div>
    </el-form-item>
    <el-form-item label="可接受答案">
      <el-input v-model="answer.acceptedText" type="textarea" :rows="2" placeholder="每行一个，例如：氢气&#10;H2&#10;H₂；纯图片答案可留空，学生需对照图片自查" />
    </el-form-item>
    <el-form-item label="必答关键词">
      <el-input v-model="answer.requiredText" type="textarea" :rows="2" placeholder="每组一行，同组备选用 | 分隔；留空则按可接受答案判分" />
    </el-form-item>
    <el-form-item label="分级提示">
      <el-input v-model="answer.hintsText" type="textarea" :rows="2" placeholder="每行一级，最多 6 级" />
    </el-form-item>
    <el-form-item label="快速解析">
      <el-input v-model="answer.quickSolution" type="textarea" :rows="2" maxlength="4000" placeholder="用最短路径说明解题关键" />
    </el-form-item>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import api from '../../api'

const props = defineProps({ answer: { type: Object, required: true } })
const fileInput = ref(null)
const uploading = ref(false)

async function uploadImage(event) {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file) return
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) return ElMessage.warning('仅支持 JPEG、PNG、WebP 图片')
  if (file.size > 8 * 1024 * 1024) return ElMessage.warning('答案图片不能超过 8 MB')
  uploading.value = true
  try {
    const data = new FormData()
    data.append('file', file)
    const res = await api.post('/uploads/answer-image', data, { timeout: 30000 })
    props.answer.answerImage = res.data.url
    ElMessage.success('答案图片已上传')
  } catch { /* 拦截器已显示错误 */ } finally { uploading.value = false }
}
</script>

<style scoped>
.reference-answer, .answer-image-editor { width: 100%; }
.answer-tip { display: block; margin-top: 5px; color: #86909c; font-size: 12px; line-height: 1.5; }
.file-input { display: none; }
.answer-preview { display: block; width: min(360px, 100%); max-height: 260px; margin-top: 12px; border: 1px solid #e4e7ed; border-radius: 8px; background: #f7f8fa; }
.answer-image-editor > .el-button { margin-right: 8px; }
</style>
