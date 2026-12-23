<template>
  <div class="answer-fields">
    <el-form-item label="参考答案" required>
      <el-input v-model="answer.referenceAnswer" type="textarea" :rows="2" maxlength="8000" placeholder="完整、规范的参考答案" />
    </el-form-item>
    <el-form-item label="可接受答案">
      <el-input v-model="answer.acceptedText" type="textarea" :rows="2" placeholder="每行一个，例如：氢气&#10;H2&#10;H₂" />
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
defineProps({ answer: { type: Object, required: true } })
</script>
