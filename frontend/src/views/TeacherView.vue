<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { AxiosError } from 'axios'
import { api, errorMessage, newKey, type Page } from '../api/http'
import type { AiGenerateRequest, Course, ImportItemError, ImportPreview, ImportQuestion, ImportResult, Option, Question, Submission, SubmissionSummary, StudentStatus, TaskStatistics, TeacherTask } from '../api/types'
import CountUp from '../components/CountUp.vue'
import BarChart, { type BarItem } from '../components/BarChart.vue'
import StudyDoodle from '../components/StudyDoodle.vue'

const props = defineProps<{ mode: string }>()
const route = useRoute(), router = useRouter()
const busy = ref(false), saving = ref(false), error = ref('')
const courses = ref<Course[]>([]), course = ref<Course | null>(null), students = ref<{ id: string; displayName: string; username: string; studentNo: string | null }[]>([])
const questions = ref<Question[]>([]), bank = ref<Question[]>([]), question = ref<Question | null>(null)
const tasks = ref<TeacherTask[]>([]), task = ref<TeacherTask | null>(null)
const stats = ref<TaskStatistics | null>(null), statuses = ref<StudentStatus[]>([]), submissions = ref<SubmissionSummary[]>([]), submission = ref<Submission | null>(null)
const total = ref(0), page = ref(1), keyword = ref(''), typeFilter = ref('')
let requestNumber = 0
const overview = ref<{ courseCount: number | null; questionCount: number | null; tasks: { total: number; published: number; draft: number } | null; studentCount: number | null }>({ courseCount: null, questionCount: null, tasks: null, studentCount: null })
const courseDialog = ref(false), courseForm = reactive({ name: '', description: '' })
const questionForm = reactive({ type: 'SINGLE', stem: '', options: [{ key: 'A', text: '' }, { key: 'B', text: '' }] as Option[], correctAnswer: [] as string[], score: '1.00', explanation: '' })
const taskForm = reactive({ title: '', description: '', deadlineAt: '' })
const selected = ref<{ questionId: string; taskQuestionId?: string; content?: unknown; stem: string }[]>([])
const snapshotDialog = ref(false), snapshotIndex = ref(-1)
// 发布前预览：始终展示服务端已保存的草稿内容，保证预览与实际发布内容一致。
const previewDialog = ref(false), previewTask = ref<TeacherTask | null>(null)
// dirty 标记当前草稿是否有未保存修改；hydrating 用于屏蔽加载/回填期间的写入。
// flush: 'sync' 必须保留：默认的 'pre' 会在回填同步代码结束后才排队执行回调，
// 那时 hydrating 已复位，回填本身会被误判为用户修改。
const dirty = ref(false), hydrating = ref(false)
watch([taskForm, selected], () => { if (!hydrating.value) dirty.value = true }, { deep: true, flush: 'sync' })
const importText = ref(''), importWarnings = ref<string[]>([]), importRows = ref<{ key: string; question: ImportQuestion | null; errors: string[] }[]>([])
const previewing = ref(false)
const aiForm = reactive({ topic: '', type: 'SINGLE', count: 5, difficulty: '', score: '' })
const generating = ref(false)
const aiPanel = ref<HTMLElement | null>(null), aiTopicRef = ref<{ focus: () => void } | null>(null), importResultRef = ref<HTMLElement | null>(null)
const courseId = computed(() => String(route.params.id || course.value?.id || task.value?.courseId || question.value?.courseId || ''))
const backPath = computed(() => {
  if (props.mode === 'course') return '/teacher/courses'
  if (props.mode === 'questions' || props.mode === 'tasks') return `/teacher/courses/${courseId.value}`
  if (props.mode === 'question-edit' || props.mode === 'question-import') return `/teacher/courses/${courseId.value}/questions`
  if (props.mode === 'task-edit') return `/teacher/courses/${courseId.value}/tasks`
  if (props.mode === 'task') return `/teacher/courses/${courseId.value}/tasks`
  if (props.mode === 'results') return `/teacher/tasks/${route.params.taskId}`
  return task.value ? `/teacher/tasks/${task.value.id}/results` : '/teacher/courses'
})
const title = computed(() => ({ courses: '课程管理', course: course.value?.name || '课程详情', questions: '课程题库', 'question-edit': route.params.questionId ? '编辑题目' : '新建题目', 'question-import': '批量导入题目', tasks: '练习任务', 'task-edit': route.params.taskId ? '编辑任务草稿' : '创建练习任务', task: task.value?.title || '任务详情', results: '成绩统计', submission: '答卷详情' })[props.mode] || '')
const questionType = (value: string) => ({ SINGLE: '单选题', MULTIPLE: '多选题', JUDGMENT: '判断题' })[value as 'SINGLE' | 'MULTIPLE' | 'JUDGMENT'] || value
const formatTime = (value?: string | null) => value ? new Date(value).toLocaleString('zh-CN') : '未设置'
const datetimeLocal = (value?: string | null) => value ? new Date(new Date(value).getTime() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 16) : ''

async function load() {
  const request = ++requestNumber
  error.value = ''; busy.value = true
  try {
    const id = String(route.params.id || ''), taskId = String(route.params.taskId || '')
    if (props.mode === 'courses') {
      const p = await api<Page<Course>>('GET', '/teacher/courses', undefined, { params: { page: page.value, size: 20 } })
      if (request !== requestNumber) return
      courses.value = p.items; total.value = p.total
      void loadOverview(request)
    }
    if (props.mode === 'course') {
      const [c, s] = await Promise.all([
        api<Course>('GET', `/teacher/courses/${id}`),
        api<Page<typeof students.value[number]>>('GET', `/teacher/courses/${id}/students`, undefined, { params: { size: 100 } }),
      ])
      if (request !== requestNumber) return
      course.value = c; students.value = s.items
    }
    if (props.mode === 'questions') {
      const p = await api<Page<Question>>('GET', `/teacher/courses/${id}/questions`, undefined, { params: { page: page.value, size: 20, keyword: keyword.value || undefined, type: typeFilter.value || undefined } })
      if (request !== requestNumber) return
      questions.value = p.items; total.value = p.total
    }
    if (props.mode === 'question-edit') {
      if (route.params.questionId) {
        const q = await api<Question>('GET', `/teacher/questions/${route.params.questionId}`)
        if (request !== requestNumber) return
        question.value = q
        Object.assign(questionForm, { type: q.type, stem: q.stem, options: q.options.map(o => ({ ...o })), correctAnswer: [...q.correctAnswer], score: q.score, explanation: q.explanation || '' })
      } else {
        if (request !== requestNumber) return
        question.value = null
        Object.assign(questionForm, { type: 'SINGLE', stem: '', options: [{ key: 'A', text: '' }, { key: 'B', text: '' }], correctAnswer: [], score: '1.00', explanation: '' })
      }
    }
    if (props.mode === 'tasks') {
      const p = await api<Page<TeacherTask>>('GET', `/teacher/courses/${id}/tasks`, undefined, { params: { page: page.value, size: 20 } })
      if (request !== requestNumber) return
      tasks.value = p.items; total.value = p.total
    }
    if (props.mode === 'task-edit') {
      hydrating.value = true
      try {
        if (taskId) {
          const t = await api<TeacherTask>('GET', `/teacher/tasks/${taskId}`)
          if (request !== requestNumber) return
          task.value = t
          Object.assign(taskForm, { title: t.title, description: t.description || '', deadlineAt: datetimeLocal(t.deadlineAt) })
          selected.value = t.questions.map(q => ({ questionId: q.questionId, taskQuestionId: q.taskQuestionId, stem: q.stem }))
        } else {
          if (request !== requestNumber) return
          task.value = null; selected.value = []
          Object.assign(taskForm, { title: '', description: '', deadlineAt: '' })
        }
      } finally { hydrating.value = false; if (request === requestNumber) dirty.value = false }
      const cid = task.value?.courseId || id
      const b = await api<Page<Question>>('GET', `/teacher/courses/${cid}/questions`, undefined, { params: { size: 100 } })
      if (request !== requestNumber) return
      bank.value = b.items
    }
    if (props.mode === 'task' || props.mode === 'results') {
      const t = await api<TeacherTask>('GET', `/teacher/tasks/${taskId}`)
      if (request !== requestNumber) return
      task.value = t
    }
    if (props.mode === 'results') {
      const [st, ss, sb] = await Promise.all([
        api<TaskStatistics>('GET', `/teacher/tasks/${taskId}/statistics`),
        api<Page<StudentStatus>>('GET', `/teacher/tasks/${taskId}/students`, undefined, { params: { size: 100 } }),
        api<Page<SubmissionSummary>>('GET', `/teacher/tasks/${taskId}/submissions`, undefined, { params: { size: 100 } }),
      ])
      if (request !== requestNumber) return
      stats.value = st; statuses.value = ss.items; submissions.value = sb.items
    }
    if (props.mode === 'submission') {
      const s = await api<Submission>('GET', `/teacher/submissions/${route.params.submissionId}`)
      if (request !== requestNumber) return
      submission.value = s
      task.value = await api<TeacherTask>('GET', `/teacher/tasks/${s.taskId}`)
      if (request !== requestNumber) return
    }
  } catch (e) { if (request === requestNumber) error.value = errorMessage(e) }
  finally { if (request === requestNumber) busy.value = false }
}
watch(() => route.fullPath, () => { void load(); void focusAiPanel() }, { immediate: true })
async function loadOverview(request: number) {
  try {
    const all = (await api<Page<Course>>('GET', '/teacher/courses', undefined, { params: { size: 100 } })).items
    if (request !== requestNumber) return
    const [qRes, tRes, sRes] = await Promise.all([
      Promise.allSettled(all.map(c => api<Page<Question>>('GET', `/teacher/courses/${c.id}/questions`, undefined, { params: { size: 1 } }))),
      Promise.allSettled(all.map(c => api<Page<TeacherTask>>('GET', `/teacher/courses/${c.id}/tasks`, undefined, { params: { size: 100 } }))),
      Promise.allSettled(all.map(c => api<Page<unknown>>('GET', `/teacher/courses/${c.id}/students`, undefined, { params: { size: 1 } }))),
    ])
    if (request !== requestNumber) return
    const allOk = <T>(arr: PromiseSettledResult<T>[]): arr is PromiseFulfilledResult<T>[] => arr.every(r => r.status === 'fulfilled')
    const sumTotal = (arr: PromiseFulfilledResult<Page<unknown>>[]) => arr.reduce((acc, r) => acc + r.value.total, 0)
    const taskItems = allOk(tRes) ? tRes.flatMap(r => r.value.items) : []
    overview.value = {
      courseCount: all.length,
      questionCount: allOk(qRes) ? sumTotal(qRes) : null,
      tasks: allOk(tRes) ? { total: taskItems.length, published: taskItems.filter(t => t.status === 'PUBLISHED').length, draft: taskItems.filter(t => t.status === 'DRAFT').length } : null,
      studentCount: allOk(sRes) ? sumTotal(sRes) : null,
    }
  } catch { if (request === requestNumber) overview.value = { courseCount: null, questionCount: null, tasks: null, studentCount: null } }
}
function back() { void router.push(backPath.value) }
async function createCourse() {
  if (!courseForm.name.trim()) return ElMessage.warning('请输入课程名称')
  saving.value = true
  try { const created = await api<Course>('POST', '/teacher/courses', courseForm); courseDialog.value = false; await router.push(`/teacher/courses/${created.id}`); ElMessage.success('课程已创建') }
  catch (e) { ElMessage.error(errorMessage(e)) } finally { saving.value = false }
}
async function updateCourse() {
  if (!course.value || !courseForm.name.trim()) return ElMessage.warning('请输入课程名称')
  saving.value = true
  try { course.value = await api<Course>('PATCH', `/teacher/courses/${course.value.id}`, courseForm); courseDialog.value = false; ElMessage.success('课程已保存') }
  catch (e) { ElMessage.error(errorMessage(e)) } finally { saving.value = false }
}
function openCourseEdit() { if (!course.value) return; Object.assign(courseForm, { name: course.value.name, description: course.value.description || '' }); courseDialog.value = true }
async function resetCode() {
  if (!course.value) return
  try { await ElMessageBox.confirm('重置后旧邀请码立即失效，已加入学生不受影响。确定重置吗？', '重置邀请码', { type: 'warning' }); course.value = await api<Course>('POST', `/teacher/courses/${course.value.id}/invite-code/reset`); ElMessage.success('邀请码已重置') }
  catch (e) { if (e !== 'cancel') ElMessage.error(errorMessage(e)) }
}
async function copyText(text: string, label: string) {
  try {
    if (navigator.clipboard?.writeText) await navigator.clipboard.writeText(text)
    else {
      const area = document.createElement('textarea')
      area.value = text; area.style.position = 'fixed'; area.style.opacity = '0'
      document.body.appendChild(area); area.select(); document.execCommand('copy'); area.remove()
    }
    ElMessage.success(`${label}已复制到剪贴板`)
  } catch { ElMessage.warning('复制失败，请手动选择复制') }
}
function copyInvite() { if (course.value?.inviteCode) void copyText(course.value.inviteCode, '邀请码') }
async function copyQuestion(q: Question) {
  saving.value = true
  try {
    await api<Question>('POST', `/teacher/courses/${q.courseId}/questions`, { type: q.type, stem: q.stem, options: q.options.map(o => ({ ...o })), correctAnswer: [...q.correctAnswer], score: q.score, explanation: q.explanation || '' })
    ElMessage.success('已复制到本课程题库')
    await load()
  } catch (e) { ElMessage.error(errorMessage(e)) } finally { saving.value = false }
}
const scoreDistribution = computed<BarItem[]>(() => {
  const totalScore = Number(task.value?.totalScore ?? 0)
  if (!totalScore || !statuses.value.length) return []
  const bucketCount = 10
  const width = totalScore / bucketCount
  const counts = Array<number>(bucketCount).fill(0)
  for (const s of statuses.value) {
    if (s.bestScore == null) continue
    const value = Number(s.bestScore)
    counts[Math.min(bucketCount - 1, Math.floor(value / width))]++
  }
  const fmt = (n: number) => String(Math.round(n * 10) / 10)
  return counts.map((count, i) => ({ label: `${fmt(i * width)}–${fmt((i + 1) * width)}`, value: count, hint: count ? `${count} 人` : undefined }))
})
const questionAccItems = computed<BarItem[]>(() => (stats.value?.questionStatistics || []).map((q, i) => {
  const stem = task.value?.questions.find(item => item.taskQuestionId === q.taskQuestionId)?.stem ?? `第 ${i + 1} 题`
  return {
    label: stem,
    value: q.accuracy == null ? null : Number(q.accuracy),
  }
}))
function switchType(value: string) { questionForm.type = value; questionForm.correctAnswer = []; if (value === 'JUDGMENT') questionForm.options = [{ key: 'A', text: '正确' }, { key: 'B', text: '错误' }] }
function addOption() { if (questionForm.options.length < 26) questionForm.options.push({ key: String.fromCharCode(65 + questionForm.options.length), text: '' }) }
function removeOption() { if (questionForm.options.length > 2) { const removed = questionForm.options.pop(); questionForm.correctAnswer = questionForm.correctAnswer.filter(k => k !== removed?.key) } }
function toggleAnswer(key: string) {
  questionForm.correctAnswer = questionForm.type === 'MULTIPLE' ? (questionForm.correctAnswer.includes(key) ? questionForm.correctAnswer.filter(k => k !== key) : [...questionForm.correctAnswer, key]) : [key]
}
function validQuestion() {
  if (!questionForm.stem.trim() || questionForm.options.some(o => !o.text.trim())) return '请填写题干及全部选项'
  if (questionForm.correctAnswer.length < (questionForm.type === 'MULTIPLE' ? 2 : 1)) return '请设置符合题型要求的正确答案'
  if (!/^\d+(\.\d{1,2})?$/.test(questionForm.score) || Number(questionForm.score) <= 0 || Number(questionForm.score) > 999999.99) return '分值须大于零且最多两位小数'
  return ''
}
function questionBody() { return { type: questionForm.type, stem: questionForm.stem.trim(), options: questionForm.options, correctAnswer: questionForm.correctAnswer, score: questionForm.score, explanation: questionForm.explanation } }
async function saveQuestion() {
  const validation = validQuestion(); if (validation) return ElMessage.warning(validation)
  saving.value = true
  try {
    const q = route.params.questionId ? await api<Question>('PATCH', `/teacher/questions/${route.params.questionId}`, questionBody()) : await api<Question>('POST', `/teacher/courses/${courseId.value}/questions`, questionBody())
    ElMessage.success('题目已保存'); await router.push(`/teacher/courses/${q.courseId}/questions`)
  } catch (e) { ElMessage.error(errorMessage(e)) } finally { saving.value = false }
}
async function saveTask() {
  if (!taskForm.title.trim()) { ElMessage.warning('请输入任务名称'); return false }
  if (!taskForm.deadlineAt) { ElMessage.warning('请选择截止时间'); return false }
  const body = { title: taskForm.title.trim(), description: taskForm.description, deadlineAt: new Date(taskForm.deadlineAt).toISOString() }
  saving.value = true
  try {
    if (task.value) {
      await api<TeacherTask>('PATCH', `/teacher/tasks/${task.value.id}`, body)
      task.value = await api<TeacherTask>('PUT', `/teacher/tasks/${task.value.id}/questions`, { questions: selected.value.map(s => ({ questionId: s.questionId, taskQuestionId: s.taskQuestionId, content: s.content })) })
      ElMessage.success('草稿已保存')
    } else {
      task.value = await api<TeacherTask>('POST', `/teacher/courses/${courseId.value}/tasks`, body)
      if (selected.value.length) task.value = await api<TeacherTask>('PUT', `/teacher/tasks/${task.value.id}/questions`, { questions: selected.value.map(s => ({ questionId: s.questionId, content: s.content })) })
      ElMessage.success('草稿已创建'); await router.replace(`/teacher/tasks/${task.value.id}/edit`)
    }
    dirty.value = false
    return true
  } catch (e) { ElMessage.error(errorMessage(e)); return false }
  finally { saving.value = false }
}
async function publish() {
  if (!task.value) return ElMessage.warning('请先保存草稿')
  if (dirty.value) return ElMessage.warning('有未保存的修改，请先保存草稿再发布')
  try { await ElMessageBox.confirm('发布后题目、答案、分值、解析及截止时间完全锁定，也不能撤回。请确认已保存并核对。', '发布任务', { type: 'warning' }); await api('POST', `/teacher/tasks/${task.value.id}/publish`); ElMessage.success('任务已发布'); await router.push(`/teacher/tasks/${task.value.id}`) }
  catch (e) { if (e !== 'cancel') ElMessage.error(errorMessage(e)) }
}
// 发布前预览：有未保存修改时先保存草稿，再重新读取服务端草稿，确保预览内容与发布内容一致。
async function openPreview() {
  if (!task.value) return ElMessage.warning('请先保存草稿')
  if (dirty.value) {
    try { await ElMessageBox.confirm('当前有未保存的修改，预览前会先保存草稿。是否继续？', '保存并预览', { type: 'warning' }) }
    catch { return }
    if (!await saveTask() || !task.value) return
  }
  saving.value = true
  try {
    previewTask.value = await api<TeacherTask>('GET', `/teacher/tasks/${task.value.id}`)
    previewDialog.value = true
  } catch (e) { ElMessage.error(errorMessage(e)) } finally { saving.value = false }
}
async function publishFromPreview() {
  if (!previewTask.value) return
  saving.value = true
  try { await api('POST', `/teacher/tasks/${previewTask.value.id}/publish`); previewDialog.value = false; ElMessage.success('任务已发布'); await router.push(`/teacher/tasks/${previewTask.value.id}`) }
  catch (e) { ElMessage.error(errorMessage(e)) } finally { saving.value = false }
}
async function copyTask() {
  if (!task.value) return
  try { const copy = await api<TeacherTask>('POST', `/teacher/tasks/${task.value.id}/copies`); ElMessage.success('已生成新草稿'); await router.push(`/teacher/tasks/${copy.id}/edit`) }
  catch (e) { ElMessage.error(errorMessage(e)) }
}
function addSelection(id: string) { if (selected.value.some(s => s.questionId === id)) return; const q = bank.value.find(q => q.id === id); if (q) selected.value.push({ questionId: q.id, stem: q.stem }) }
function moveSelection(index: number, direction: number) { const next = index + direction; if (next < 0 || next >= selected.value.length) return; const [item] = selected.value.splice(index, 1); if (item) selected.value.splice(next, 0, item) }
function editSnapshot(index: number) {
  const s = selected.value[index], q = task.value?.questions.find(q => q.taskQuestionId === s?.taskQuestionId) || bank.value.find(q => q.id === s?.questionId)
  if (!s || !q) return
  Object.assign(questionForm, { type: q.type, stem: q.stem, options: q.options.map(o => ({ ...o })), correctAnswer: [...q.correctAnswer], score: q.score, explanation: q.explanation || '' })
  snapshotIndex.value = index; snapshotDialog.value = true
}
function saveSnapshot() { const validation = validQuestion(); if (validation) return ElMessage.warning(validation); const s = selected.value[snapshotIndex.value]; if (s) { s.content = questionBody(); s.stem = questionForm.stem }; snapshotDialog.value = false }
const importSample = `【单选】Java 语言中，以下哪个是基本数据类型？
A. int
B. String
C. long
答案：A
解析：String 是引用类型，int 和 long 是基本类型。

【多选】以下哪些属于关系型数据库？
A. MySQL
B. Redis
C. PostgreSQL
D. MongoDB
答案：AC
解析：Redis 是键值存储，MongoDB 是文档数据库。

【判断】HTTP 是无状态协议。
答案：正确
解析：每个请求相互独立，服务器不保留请求之间的状态。`
function fillImportSample() { importText.value = importSample; importRows.value = []; importWarnings.value = [] }
const validImportCount = computed(() => importRows.value.filter(row => row.question).length)
async function parseImport() {
  if (!importText.value.trim()) return ElMessage.warning('请先粘贴题目文本')
  previewing.value = true
  try {
    const preview = await api<ImportPreview>('POST', `/teacher/courses/${courseId.value}/questions/import/preview`, { text: importText.value })
    importWarnings.value = preview.warnings
    importRows.value = preview.items.map(item => ({ key: newKey(), question: item.question, errors: item.errors }))
    if (!preview.items.length) ElMessage.info('未解析到任何题目，请检查格式')
  } catch (e) { ElMessage.error(errorMessage(e)) } finally { previewing.value = false }
}
async function saveImport() {
  if (!validImportCount.value) return ElMessage.warning('没有可保存的题目')
  const sentRows: number[] = []
  const items = importRows.value.flatMap((row, i) => row.question ? (sentRows.push(i), [row.question]) : [])
  saving.value = true
  try {
    await api<ImportResult>('POST', `/teacher/courses/${courseId.value}/questions/import`, { items })
    ElMessage.success(`已导入 ${items.length} 道题目`)
    await router.push(`/teacher/courses/${courseId.value}/questions`)
  } catch (e) {
    if (e instanceof AxiosError && (e.response?.data as { code?: string; data?: ImportItemError[] })?.code === 'IMPORT_INVALID_ITEMS') {
      const perItem = (e.response!.data as { data: ImportItemError[] }).data || []
      importRows.value = importRows.value.map(row => ({ ...row, errors: [] }))
      for (const err of perItem) { const row = importRows.value[sentRows[err.index - 1]]; if (row) row.errors = [...row.errors, err.message] }
      ElMessage.error('部分题目未通过校验，本次未保存任何题目，请修改标红的题目后重试')
    } else {
      ElMessage.error(errorMessage(e))
    }
  } finally { saving.value = false }
}
async function generateAi() {
  if (!aiForm.topic.trim()) return ElMessage.warning('请填写出题主题')
  if (aiForm.score && (!/^\d+(\.\d{1,2})?$/.test(aiForm.score) || Number(aiForm.score) <= 0)) return ElMessage.warning('分值须大于零且最多两位小数')
  const body: AiGenerateRequest = {
    topic: aiForm.topic.trim(),
    type: aiForm.type,
    count: aiForm.count || 5,
    difficulty: aiForm.difficulty || undefined,
    score: aiForm.score || undefined,
  }
  generating.value = true
  try {
    const preview = await api<ImportPreview>('POST', `/teacher/courses/${courseId.value}/questions/ai-generate`, body, { timeout: 150_000 })
    importWarnings.value = preview.warnings
    importRows.value = preview.items.map(item => ({ key: newKey(), question: item.question, errors: item.errors }))
    if (preview.items.length) {
      ElMessage.success(`AI 已生成 ${preview.items.length} 道题目，请预览确认后保存`)
      void nextTick(() => importResultRef.value?.scrollIntoView({ behavior: 'smooth', block: 'start' }))
    } else ElMessage.info('AI 未生成可解析的题目，请调整主题或题型后重试')
  } catch (e) { ElMessage.error(errorMessage(e)) } finally { generating.value = false }
}
async function focusAiPanel() {
  if (props.mode !== 'question-import' || route.query.source !== 'ai') return
  await nextTick()
  aiPanel.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  aiTopicRef.value?.focus()
}
</script>

<template>
  <div v-loading="busy">
    <div class="page-head"><div><el-button v-if="mode !== 'courses'" text class="back" @click="back">← 返回上一级</el-button><p class="eyebrow">TEACHER WORKSPACE</p><h1>{{ title }}</h1></div>
      <el-button v-if="mode === 'courses'" type="primary" @click="Object.assign(courseForm, { name: '', description: '' }); courseDialog = true">创建课程</el-button>
      <el-button v-if="mode === 'questions'" @click="router.push(`/teacher/courses/${courseId}/questions/import`)">批量导入</el-button>
      <el-button v-if="mode === 'questions'" @click="router.push(`/teacher/courses/${courseId}/questions/import?source=ai`)">AI 出题</el-button>
      <el-button v-if="mode === 'questions'" type="primary" @click="router.push(`/teacher/courses/${courseId}/questions/new`)">新建题目</el-button>
      <el-button v-if="mode === 'tasks'" type="primary" @click="router.push(`/teacher/courses/${courseId}/tasks/new`)">创建任务</el-button>
    </div>
    <el-alert v-if="error" :title="error" type="error" show-icon class="space" @close="error = ''" />

    <section v-if="mode === 'courses' && overview.courseCount != null" class="overview-grid">
      <div class="metric"><span class="metric-label">我的课程</span><StudyDoodle name="book" class="metric-doodle" /><strong><CountUp :value="overview.courseCount" /></strong><small>全部课程</small></div>
      <div class="metric"><span class="metric-label">题库题目</span><StudyDoodle name="pencil" class="metric-doodle" /><strong><CountUp :value="overview.questionCount" /></strong><small>所有课程题目合计</small></div>
      <div class="metric"><span class="metric-label">练习任务</span><StudyDoodle name="trophy" class="metric-doodle" /><strong><CountUp :value="overview.tasks?.total ?? null" /></strong><small>{{ overview.tasks ? `已发布 ${overview.tasks.published} · 草稿 ${overview.tasks.draft}` : '部分数据加载失败' }}</small></div>
      <div class="metric"><span class="metric-label">学生人数</span><StudyDoodle name="sun" class="metric-doodle" /><strong><CountUp :value="overview.studentCount" /></strong><small>加入人次（同一学生多课程重复计）</small></div>
    </section>
    <section v-if="mode === 'courses'" class="grid-cards">
      <button v-for="c in courses" :key="c.id" class="course-card" @click="router.push(`/teacher/courses/${c.id}`)"><span class="eyebrow">我的课程</span><h2>{{ c.name }}</h2><p class="muted">{{ c.description || '暂无课程介绍' }}</p><span class="text-link">查看课程 →</span></button>
      <el-empty v-if="!courses.length && !busy" description="还没有课程，先创建一门课程" />
    </section>
    <section v-if="mode === 'course' && course" class="stack">
      <div class="panel"><div class="row between"><h2>课程信息</h2><el-button @click="openCourseEdit">编辑课程</el-button></div><p>{{ course.description || '暂无课程介绍' }}</p><div class="invite"><span>加入邀请码：<strong>{{ course.inviteCode }}</strong></span><div class="row" style="flex:none"><el-button size="small" @click="copyInvite">复制邀请码</el-button><el-button size="small" @click="resetCode">重置邀请码</el-button></div></div><p class="muted">学生输入有效邀请码后直接加入课程，无需审批。</p></div>
      <div class="grid-cards"><RouterLink class="course-card" :to="`/teacher/courses/${course.id}/questions`"><h2>题库管理</h2><p>维护本课程独立题库</p><span class="text-link">进入题库 →</span></RouterLink><RouterLink class="course-card" :to="`/teacher/courses/${course.id}/tasks`"><h2>练习任务</h2><p>创建草稿、发布任务与查看成绩</p><span class="text-link">查看任务 →</span></RouterLink></div>
      <RouterLink class="course-card" :to="`/teacher/courses/${course.id}/results`"><h2>成绩统计</h2><p class="muted">查看每项任务的提交率、班级平均分、正确率，以及学生答卷。</p><span class="text-link">查看任务成绩 →</span></RouterLink>
      <div class="panel"><h2>课程学生</h2><el-table :data="students" class="table"><el-table-column prop="displayName" label="姓名" /><el-table-column prop="username" label="账号" /><el-table-column prop="studentNo" label="学号" /></el-table><el-empty v-if="!students.length" description="暂无学生加入" :image-size="70" /></div>
    </section>
    <section v-if="mode === 'questions'" class="panel"><div class="row filters"><el-input v-model="keyword" placeholder="搜索题干" clearable @keyup.enter="page = 1; load()" /><el-select v-model="typeFilter" placeholder="全部题型" clearable @change="page = 1; load()"><el-option label="单选题" value="SINGLE" /><el-option label="多选题" value="MULTIPLE" /><el-option label="判断题" value="JUDGMENT" /></el-select><el-button @click="page = 1; load()">查询</el-button></div><el-table :data="questions" class="table"><el-table-column prop="stem" label="题干" min-width="260" show-overflow-tooltip /><el-table-column label="题型" width="100"><template #default="scope">{{ questionType(scope.row.type) }}</template></el-table-column><el-table-column prop="score" label="分值" width="90" /><el-table-column label="操作" width="150"><template #default="scope"><el-button link type="primary" @click="router.push(`/teacher/questions/${scope.row.id}/edit`)">编辑</el-button><el-button link @click="copyQuestion(scope.row)">复制</el-button></template></el-table-column></el-table><el-empty v-if="!questions.length && !busy" description="没有符合条件的题目" :image-size="70" /><el-pagination v-if="total > 20" v-model:current-page="page" layout="prev, pager, next" :total="total" :page-size="20" @current-change="load" /></section>
    <section v-if="mode === 'question-edit'" class="panel form-panel"><p v-if="route.params.questionId" class="muted">编辑题库原题不会改变已经发布的任务快照。</p><el-form label-position="top" @submit.prevent="saveQuestion"><el-form-item label="题型"><el-select :model-value="questionForm.type" @change="switchType"><el-option label="单选题" value="SINGLE" /><el-option label="多选题" value="MULTIPLE" /><el-option label="判断题" value="JUDGMENT" /></el-select></el-form-item><el-form-item label="题干"><el-input v-model="questionForm.stem" type="textarea" :rows="3" maxlength="10000" show-word-limit /></el-form-item><div class="row between"><h3>选项与标准答案</h3><div v-if="questionForm.type !== 'JUDGMENT'"><el-button @click="removeOption">减少选项</el-button><el-button @click="addOption">增加选项</el-button></div></div><div v-for="o in questionForm.options" :key="o.key" class="option-edit"><el-checkbox :model-value="questionForm.correctAnswer.includes(o.key)" @change="toggleAnswer(o.key)">{{ o.key }} · 正确</el-checkbox><el-input v-model="o.text" :disabled="questionForm.type === 'JUDGMENT'" :placeholder="`选项 ${o.key}`" /></div><p class="muted">多选题至少设置两个正确选项，只有完整匹配才得分。</p><el-form-item label="分值"><el-input v-model="questionForm.score" placeholder="例如 2.50" /></el-form-item><el-form-item label="解析"><el-input v-model="questionForm.explanation" type="textarea" :rows="3" maxlength="10000" show-word-limit /></el-form-item><el-button type="primary" native-type="submit" :loading="saving">保存题目</el-button></el-form></section>
    <section v-if="mode === 'question-import'" class="stack">
      <div ref="aiPanel" class="panel form-panel">
        <h2>AI 智能出题</h2>
        <p class="muted">填写出题主题，AI 自动生成题目并直接进入下方解析预览，确认无误后一键保存到本课程题库；生成通常需要 10–60 秒。题目内容由 AI 生成，正确性请在预览中把关。</p>
        <el-form label-position="top" @submit.prevent="generateAi">
          <el-form-item label="出题主题"><el-input ref="aiTopicRef" v-model="aiForm.topic" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="例如：Java 面向对象基础，围绕封装、继承、多态出题" /></el-form-item>
          <div class="row ai-fields">
            <el-form-item label="题型"><el-select v-model="aiForm.type" style="width:170px"><el-option label="单选题" value="SINGLE" /><el-option label="多选题" value="MULTIPLE" /><el-option label="判断题" value="JUDGMENT" /></el-select></el-form-item>
            <el-form-item label="数量（1–20）"><el-input-number v-model="aiForm.count" :min="1" :max="20" /></el-form-item>
            <el-form-item label="难度"><el-select v-model="aiForm.difficulty" clearable placeholder="不限" style="width:170px"><el-option label="简单" value="EASY" /><el-option label="中等" value="MEDIUM" /><el-option label="较难" value="HARD" /></el-select></el-form-item>
            <el-form-item label="分值"><el-input v-model="aiForm.score" placeholder="留空按题型默认 2/2/4" style="width:190px" /></el-form-item>
          </div>
          <el-button type="primary" native-type="submit" :loading="generating">{{ generating ? '正在生成，请稍候…' : '生成题目' }}</el-button>
        </el-form>
      </div>
      <div class="panel form-panel">
        <h2>粘贴题目文本</h2>
        <p class="muted">把网页或 Word 中的题目直接复制粘贴到下面，系统自动解析成多道题。先解析预览、确认无误后一键保存到本课程题库，每次最多 100 道。</p>
        <el-input v-model="importText" type="textarea" :rows="11" maxlength="100000" show-word-limit placeholder="例如：&#10;【单选】Java 语言中，以下哪个是基本数据类型？&#10;A. int&#10;B. String&#10;答案：A" />
        <div class="row" style="margin-top:14px">
          <el-button @click="fillImportSample">填入示例</el-button>
          <el-button type="primary" :loading="previewing" @click="parseImport">解析预览</el-button>
        </div>
        <el-collapse style="margin-top:16px"><el-collapse-item title="支持哪些格式？点击查看">
          <p>每道题以【单选】【多选】【判断】开头（也可写 单选题/多选题/判断题，前面可带「1.」序号）；题干写在标记同一行或后续行。</p>
          <p>选项行如「A. int」（分隔符支持 . 、 ． : ： ) ））；答案行「答案：A」；多选答案写「AC」或「A、C」；解析行「解析：…」与分值行「分值：2.50」可省略，默认单选/判断 2 分、多选 4 分。</p>
          <p>判断题可不写选项（自动生成「A 正确、B 错误」），答案写 正确/错误/√/×/A/B。</p>
          <p>题目标记之前的文字会被忽略并提示；重复的答案行、无法识别的行会作为该题错误标出。</p>
        </el-collapse-item></el-collapse>
      </div>
      <div v-if="importWarnings.length" class="panel"><h3>提示</h3><p v-for="w in importWarnings" :key="w" class="muted">{{ w }}</p></div>
      <div v-if="importRows.length" ref="importResultRef" class="panel">
        <div class="row between" style="margin-bottom:6px"><h2 style="margin-bottom:0">解析结果（{{ importRows.length }} 道）</h2><el-button type="primary" :loading="saving" @click="saveImport">保存全部有效题目（{{ validImportCount }} 道）</el-button></div>
        <p class="muted">保存前可修改分值或移除不需要的题目；带错误的题目不会保存。保存后回到题库列表可继续编辑。</p>
        <el-table :data="importRows" row-key="key" class="table">
          <el-table-column label="序号" width="70"><template #default="scope">{{ scope.$index + 1 }}</template></el-table-column>
          <el-table-column label="题型" width="90"><template #default="scope">{{ scope.row.question ? questionType(scope.row.question.type) : '—' }}</template></el-table-column>
          <el-table-column label="题干与选项" min-width="300">
            <template #default="scope">
              <template v-if="scope.row.question">
                <p class="import-stem">{{ scope.row.question.stem }}</p>
                <p v-for="o in scope.row.question.options" :key="o.key" class="muted import-line">{{ o.key }}. {{ o.text }}</p>
                <p class="muted">答案：{{ scope.row.question.correctAnswer.join('、') }}</p>
              </template>
              <p v-for="(err, i) in scope.row.errors" :key="i" class="import-error">{{ err }}</p>
            </template>
          </el-table-column>
          <el-table-column label="分值" width="130"><template #default="scope"><el-input v-if="scope.row.question" v-model="scope.row.question.score" size="small" /></template></el-table-column>
          <el-table-column label="操作" width="80"><template #default="scope"><el-button link type="danger" @click="importRows.splice(scope.$index, 1)">移除</el-button></template></el-table-column>
        </el-table>
      </div>
    </section>
    <section v-if="mode === 'tasks'" class="panel"><el-table :data="tasks" class="table"><el-table-column prop="title" label="任务名称" min-width="210" /><el-table-column label="状态" width="100"><template #default="scope"><el-tag :type="scope.row.status === 'PUBLISHED' ? 'success' : 'info'">{{ scope.row.status === 'PUBLISHED' ? '已发布' : '草稿' }}</el-tag></template></el-table-column><el-table-column label="截止时间" min-width="160"><template #default="scope">{{ formatTime(scope.row.deadlineAt) }}</template></el-table-column><el-table-column label="操作" min-width="170"><template #default="scope"><el-button link type="primary" @click="router.push(scope.row.status === 'DRAFT' ? `/teacher/tasks/${scope.row.id}/edit` : `/teacher/tasks/${scope.row.id}`)">{{ scope.row.status === 'DRAFT' ? '编辑草稿' : '查看任务' }}</el-button><el-button v-if="scope.row.status === 'PUBLISHED'" link @click="router.push(`/teacher/tasks/${scope.row.id}/results`)">成绩</el-button></template></el-table-column></el-table><el-empty v-if="!tasks.length && !busy" description="还没有练习任务" :image-size="70" /></section>
    <section v-if="mode === 'task-edit'" class="stack"><div class="panel form-panel"><h2>任务信息</h2><el-form label-position="top" @submit.prevent="saveTask"><el-form-item label="任务名称"><el-input v-model="taskForm.title" maxlength="100" /></el-form-item><el-form-item label="任务说明"><el-input v-model="taskForm.description" type="textarea" :rows="3" /></el-form-item><el-form-item label="截止时间"><el-input v-model="taskForm.deadlineAt" type="datetime-local" /></el-form-item><el-button type="primary" native-type="submit" :loading="saving">保存草稿</el-button><el-button v-if="task" @click="openPreview">发布前预览</el-button><el-button v-if="task" @click="publish">发布任务</el-button><span v-if="task && dirty" class="muted">有未保存的修改</span></el-form></div><div class="panel"><h2>已选题目（{{ selected.length }}）</h2><p class="muted">选题和顺序保存到独立任务副本；发布后完全锁定。修改列表后请点击“保存草稿”。</p><div v-for="(s, i) in selected" :key="s.questionId" class="list-row"><span>{{ i + 1 }}. {{ s.stem }}</span><div class="row"><el-button size="small" @click="moveSelection(i, -1)">上移</el-button><el-button size="small" @click="moveSelection(i, 1)">下移</el-button><el-button size="small" @click="editSnapshot(i)">编辑副本</el-button><el-button size="small" type="danger" text @click="selected.splice(i, 1)">移除</el-button></div></div></div><div class="panel"><h2>从本课程题库选题</h2><div v-for="q in bank" :key="q.id" class="list-row"><span>{{ questionType(q.type) }} · {{ q.stem }} · {{ q.score }} 分</span><el-button :disabled="selected.some(s => s.questionId === q.id)" @click="addSelection(q.id)">加入</el-button></div><el-empty v-if="!bank.length" description="本课程题库暂无题目" :image-size="70" /></div></section>
    <section v-if="mode === 'task' && task" class="stack"><div class="panel"><div class="row between"><div><el-tag type="success">已发布 · 只读</el-tag><h2>{{ task.title }}</h2></div><div><el-button @click="copyTask">复制为新草稿</el-button><el-button type="primary" @click="router.push(`/teacher/tasks/${task.id}/results`)">查看成绩</el-button></div></div><p>{{ task.description }}</p><p class="muted">截止：{{ formatTime(task.deadlineAt) }}　总分：{{ task.totalScore }}</p></div><div v-for="q in task.questions" :key="q.taskQuestionId" class="panel"><h3>{{ q.position }}. {{ q.stem }} <small>（{{ questionType(q.type) }} · {{ q.score }} 分）</small></h3><p v-for="o in q.options" :key="o.key" class="option-line">{{ o.key }}. {{ o.text }}</p><p>标准答案：{{ q.correctAnswer.join('、') }}</p><p class="muted">解析：{{ q.explanation || '暂无解析' }}</p></div></section>
    <section v-if="mode === 'results' && task" class="stack"><div class="panel"><div class="row between"><div><p class="eyebrow">TASK OVERVIEW</p><h2>{{ task.title }}</h2></div><el-tag type="success">已发布</el-tag></div><p class="muted">每位学生按历史最高分计入统计；并列最高分取最后一次获得最高分的答卷。</p><div class="info-grid"><span>题目数量<strong>{{ task.questions.length }}</strong></span><span>任务总分<strong>{{ task.totalScore }}</strong></span><span>截止时间<strong>{{ formatTime(task.deadlineAt) }}</strong></span></div></div><div v-if="stats" class="metric-grid"><div class="metric"><span class="metric-label">提交率</span><strong><CountUp :value="stats.submissionRate == null ? '暂无数据' : `${stats.submissionRate}%`" /></strong><small>{{ stats.submittedStudentCount }} / {{ stats.memberCount }} 位成员</small><div class="metric-bar"><span :style="{ width: `${stats.submissionRate ?? 0}%` }"></span></div></div><div class="metric"><span class="metric-label">班级平均分</span><strong><CountUp :value="stats.averageScore ?? '暂无数据'" /></strong><small>未提交学生不参与</small><div class="metric-bar"><span :style="{ width: `${Number(task.totalScore) > 0 && stats.averageScore != null ? Math.min(100, (Number(stats.averageScore) / Number(task.totalScore)) * 100) : 0}%` }"></span></div></div><div class="metric"><span class="metric-label">班级正确率</span><strong><CountUp :value="stats.accuracy == null ? '暂无数据' : `${stats.accuracy}%`" /></strong><small>{{ stats.correctQuestionCount }} 道答对</small><div class="metric-bar"><span :style="{ width: `${stats.accuracy ?? 0}%` }"></span></div></div></div><div class="panel"><h2>学生提交情况</h2><el-table :data="statuses"><el-table-column prop="displayName" label="学生" /><el-table-column prop="submissionCount" label="提交次数" /><el-table-column label="最高分"><template #default="scope">{{ scope.row.bestScore ?? '未提交' }}</template></el-table-column><el-table-column label="代表答卷"><template #default="scope"><el-button v-if="scope.row.representativeSubmissionId" link type="primary" @click="router.push(`/teacher/submissions/${scope.row.representativeSubmissionId}`)">查看</el-button><span v-else>—</span></template></el-table-column></el-table></div><div class="panel"><h2>成绩分布</h2><p class="muted">按每位学生的最高分统计（横轴为分数区间，纵轴为人数）；未提交学生不计入。</p><BarChart v-if="scoreDistribution.length" :items="scoreDistribution" unit="" :rotate-labels="true" /><el-empty v-else description="暂无学生提交，暂无成绩分布" :image-size="70" /></div><div class="panel"><h2>全部提交历史</h2><el-table :data="submissions"><el-table-column prop="studentId" label="学生 ID" /><el-table-column prop="attemptNo" label="次数" /><el-table-column prop="totalScore" label="得分" /><el-table-column label="提交时间"><template #default="scope">{{ formatTime(scope.row.submittedAt) }}</template></el-table-column><el-table-column label="答卷"><template #default="scope"><el-button link type="primary" @click="router.push(`/teacher/submissions/${scope.row.id}`)">查看</el-button></template></el-table-column></el-table></div><div v-if="stats" class="panel"><h2>逐题正确率</h2><p class="muted">按本任务已提交答卷统计每道题的正确率；图表下方显示题干，悬停可查看完整题干。</p><BarChart v-if="questionAccItems.length" :items="questionAccItems" :max="100" /><el-empty v-if="!stats.questionStatistics.length" description="暂无逐题数据" :image-size="70" /></div></section>
    <section v-if="mode === 'submission' && submission" class="stack"><div class="panel"><h2>第 {{ submission.attemptNo }} 次提交 · {{ submission.totalScore }} 分</h2><p>最高分 {{ submission.bestScore }} <el-tag v-if="submission.representativeSubmissionId === submission.id" type="success">统计代表答卷</el-tag></p><p class="muted">收到时间：{{ formatTime(submission.receivedAt) }}</p></div><div v-for="a in submission.answers" :key="a.taskQuestionId" class="panel"><h3>{{ task?.questions.find(q => q.taskQuestionId === a.taskQuestionId)?.stem }}</h3><p>学生作答：{{ a.selectedOptions.join('、') || '未作答' }}</p><p>标准答案：{{ a.correctAnswer.join('、') }} · {{ a.correct ? '正确' : '错误' }} · 得分 {{ a.earnedScore }}</p><p class="muted">解析：{{ a.explanation || '暂无解析' }}</p></div></section>

    <el-dialog v-model="courseDialog" :title="course ? '编辑课程' : '创建课程'" width="min(520px, 95vw)"><el-form label-position="top"><el-form-item label="课程名称"><el-input v-model="courseForm.name" maxlength="100" /></el-form-item><el-form-item label="课程介绍"><el-input v-model="courseForm.description" type="textarea" :rows="4" /></el-form-item></el-form><template #footer><el-button @click="courseDialog = false">取消</el-button><el-button type="primary" :loading="saving" @click="course ? updateCourse() : createCourse()">保存</el-button></template></el-dialog>
    <el-dialog v-model="snapshotDialog" title="编辑本任务题目副本" width="min(680px, 96vw)"><p class="muted">这里的修改仅作用于当前草稿副本，不改变题库原题。</p><el-form label-position="top"><el-form-item label="题干"><el-input v-model="questionForm.stem" type="textarea" /></el-form-item><div v-for="o in questionForm.options" :key="o.key" class="option-edit"><el-checkbox :model-value="questionForm.correctAnswer.includes(o.key)" @change="toggleAnswer(o.key)">{{ o.key }} · 正确</el-checkbox><el-input v-model="o.text" /></div><el-form-item label="分值"><el-input v-model="questionForm.score" /></el-form-item><el-form-item label="解析"><el-input v-model="questionForm.explanation" type="textarea" /></el-form-item></el-form><template #footer><el-button @click="snapshotDialog = false">取消</el-button><el-button type="primary" @click="saveSnapshot">保存到待提交草稿</el-button></template></el-dialog>
    <el-dialog v-model="previewDialog" title="发布前预览" width="min(860px, 96vw)">
      <div v-if="previewTask" class="stack">
        <el-alert v-if="!previewTask.questions.length" type="warning" :closable="false" title="当前任务未选择题目，发布前至少需要一道题。" />
        <p class="muted">以下内容为已保存到服务端的草稿，发布后题目、答案、分值、解析及截止时间完全锁定。</p>
        <div class="panel">
          <h2>{{ previewTask.title }}</h2>
          <p class="muted">{{ previewTask.description || '暂无任务说明' }}</p>
          <div class="info-grid">
            <span>题目数量<strong>{{ previewTask.questions.length }}</strong></span>
            <span>任务总分<strong>{{ previewTask.totalScore }}</strong></span>
            <span>截止时间<strong>{{ formatTime(previewTask.deadlineAt) }}</strong></span>
          </div>
        </div>
        <div v-for="q in previewTask.questions" :key="q.taskQuestionId" class="panel">
          <h3>{{ q.position }}. {{ q.stem }} <small>（{{ questionType(q.type) }} · {{ q.score }} 分）</small></h3>
          <p v-for="o in q.options" :key="o.key" class="option-line">{{ o.key }}. {{ o.text }}</p>
          <p>标准答案：{{ q.correctAnswer.join('、') }}</p>
          <p class="muted">解析：{{ q.explanation || '暂无解析' }}</p>
        </div>
      </div>
      <template #footer>
        <el-button @click="previewDialog = false">返回修改</el-button>
        <el-button type="primary" :disabled="!previewTask?.questions.length" :loading="saving" @click="publishFromPreview">确认发布</el-button>
      </template>
    </el-dialog>
  </div>
</template>
