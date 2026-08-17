<script setup>
import './question-edit.css'
import { computed, onMounted, ref } from 'vue'
import DatePicker from 'vue3-datepicker-next'
import { activatePromptTemplate, addFeishuBase, classifyQuestions, createPromptTemplate, deleteFeishuBase, exportQuestionsMarkdown, getBatches, getCleaningOverview, getFeishuBaseDetail, getFeishuBases, getOverview, getPromptTemplates, getQuestionDetail, getQuestionOverview, getQuestions, getSessionDetail, getSessionProjects, getSessions, getTicketDetail, getTickets, reviewTicketLink, syncFeishuBase, syncPendingSessions, syncSessions, syncTickets, updatePromptTemplate, updateQuestion, updateSession } from './api'

const activeTab = ref('dashboard')
const overview = ref({ validRate: 0, quality: {}, sources: { sessions: {}, udeskTickets: {}, feishuTickets: {} } })
const cleaningOverview = ref({ totalCount: 0, eligibleCount: 0, candidateCount: 0, knowledgeGapCount: 0, invalidCount: 0, averageScore: 0 })
const questionOverview = ref({ summary: { totalQuestions: 0, effectiveQuestions: 0, pendingQuestions: 0, coveredSessions: 0, projectCount: 0, effectiveRate: 0 }, projects: [] })
const batches = ref([])
const batchStepFilter = ref('')
const sessions = ref([])
const sessionTotal = ref(0)
const sessionPage = ref(0)
const sessionPages = ref(0)
const sessionJumpPage = ref(1)
const selectedSession = ref(null)
const sessionProjects = ref([])
const sessionFilters = ref({ gameProject: '', validity: '', keyword: '' })
const tickets = ref([])
const ticketPage = ref(0)
const ticketPages = ref(0)
const ticketTotal = ref(0)
const ticketJumpPage = ref(1)
const selectedTicket = ref(null)
const ticketSessionPage = ref(0)
const questions = ref([])
const questionPage = ref(0)
const questionPages = ref(0)
const questionTotal = ref(0)
const selectedQuestion = ref(null)
const questionSessionPage = ref(0)
const questionProject = ref('')
const questionEdit = ref({ categoryPath: '', standardQuestion: '', standardAnswer: '' })
const questionSaving = ref(false)
const questionEditMessage = ref('')
const classifying = ref(false)
const exportingQuestions = ref(false)
const classifyMessage = ref('')
const promptTemplates = ref([])
const promptSettings = ref({ id: null, templateName: '', description: '', coreQuestionPrompt: '', standardQaPrompt: '', retryPrompt: '', version: '', active: false })
const promptSaving = ref(false)
const promptMessage = ref('')
const feishuBases = ref([])
const selectedFeishuBase = ref(null)
const feishuUrl = ref('')
const feishuSaving = ref(false)
const sessionEdit = ref({ resolvedStateTitle: '', resolvedStateName: '', resolvedStateValue: '' })
const loading = ref(false)
const error = ref('')
const syncing = ref('')
const syncMessage = ref('')
const now = new Date()
const yesterday = new Date(now.getTime() - 24 * 60 * 60 * 1000)
const toLocalInput = value => new Date(value.getTime() - value.getTimezoneOffset() * 60000).toISOString().slice(0, 16)
const syncRange = ref([yesterday, now])
const ticketSyncPages = ref({ startPage: 1, endPage: 1 })
const numberFormat = new Intl.NumberFormat('zh-CN')
const steps = [
  { key: 'SESSION', index: '01', name: '同步会话', description: '按时间范围自动翻页，直到全部会话及消息详情同步完成' },
  { key: 'TICKET', index: '02', name: '同步 Udesk 工单', description: '按开始页到结束页依次同步工单及最新处理信息，每页 100 条' },
  { key: 'REPORT', index: '03', name: '同步飞书多维表格', description: '同步多维表格中的原始记录' }
]
const stepCards = computed(() => steps.map(step => ({ ...step, latest: batches.value.find(batch => batch.dataType === step.key) })))
const filteredBatches = computed(() => batches.value.filter(batch => {
  if (!batchStepFilter.value) return true
  return batch.dataType === batchStepFilter.value
}))
const batchStepName = type => ({ SESSION: '同步会话', TICKET: '同步 Udesk 工单', REPORT: '同步飞书多维表格' })[type] || type
const pageInfo = computed(() => ({
  dashboard: ['数据质量看板', '查看历史数据接入、有效性判定与异常原因'],
  operations: ['数据同步任务', '按处理步骤查看同步时间、数量和执行结果'],
  sessions: ['已同步会话', `共 ${formatNumber(sessionTotal.value)} 条会话，可查看当前会话信息`],
  tickets: ['Udesk工单', `共 ${formatNumber(ticketTotal.value)} 条工单，查看标题、内容和处理状态`],
  questions: ['问题列表', `共 ${formatNumber(questionTotal.value)} 个问题簇，查看标准问答和代表会话`]
  ,feishu: ['飞书工单', '接入多维表格并查看已同步记录']
  ,prompts: ['Prompt 设置', '配置问题提取、标准问答生成和格式重试规则']
})[activeTab.value])

const formatNumber = value => numberFormat.format(value || 0)
const formatTime = value => value ? value.replace('T', ' ').slice(0, 19) : '-'
const formatJson = value => { try { return JSON.stringify(JSON.parse(value || '{}'), null, 2) } catch { return value || '{}' } }
const formatExecutionParameters = value => {
  try {
    const data = typeof value === 'string' ? JSON.parse(value || '{}') : (value || {})
    const labels = { mode: '方式', startTime: '开始时间', endTime: '结束时间', startPage: '开始页', endPage: '结束页', sourcePage: '当前源页', sourceUrl: '飞书地址', sourceId: '飞书数据源' }
    return Object.entries(data).map(([key, item]) => `${labels[key] || key}：${item}`).join('；') || '-'
  } catch { return value || '-' }
}
const statusText = status => ({ SUCCESS: '成功', PARTIAL_SUCCESS: '部分成功', FAILED: '失败', RECEIVED: '已接收' })[status] || '未执行'
const disableFutureDate = value => value.getTime() > Date.now()
const quickRange = type => {
  const end = new Date()
  const start = new Date(end)
  if (type === 'today') start.setHours(0, 0, 0, 0)
  else if (type === 'yesterday') {
    start.setDate(start.getDate() - 1); start.setHours(0, 0, 0, 0)
    end.setDate(end.getDate() - 1); end.setHours(23, 59, 59, 999)
  } else start.setDate(start.getDate() - type)
  return [start, end]
}
const dateShortcuts = [
  { text: '今天', onClick: () => quickRange('today') },
  { text: '昨天', onClick: () => quickRange('yesterday') },
  { text: '近 7 天', onClick: () => quickRange(7) },
  { text: '近 30 天', onClick: () => quickRange(30) }
]

function switchTab(tab) { activeTab.value = tab; error.value = ''; selectedQuestion.value = null; selectedTicket.value = null }
async function loadDashboard() {
  const [a, e, f] = await Promise.all([getOverview(), getCleaningOverview(), getQuestionOverview()])
  overview.value = a; cleaningOverview.value = e; questionOverview.value = f
}
async function loadOperations() { batches.value = (await getBatches()).content || [] }
async function loadFeishuBases() { feishuBases.value = await getFeishuBases() }
async function openFeishuBase(id) { loading.value = true; error.value = ''; try { selectedFeishuBase.value = await getFeishuBaseDetail(id) } catch (exception) { error.value = exception.message } finally { loading.value = false } }
async function createFeishuBase() { if (!feishuUrl.value.trim()) return; feishuSaving.value = true; error.value = ''; syncMessage.value = ''; try { const source = await addFeishuBase(feishuUrl.value.trim()); feishuUrl.value = ''; await Promise.all([loadFeishuBases(), loadOperations(), loadDashboard()]); syncMessage.value = `飞书多维表格“${source.baseName} / ${source.tableName}”已接入并完成导入` } catch (exception) { error.value = exception.message; await loadOperations() } finally { feishuSaving.value = false } }
async function syncOperationFeishuBase(base) { feishuSaving.value = true; error.value = ''; syncMessage.value = ''; try { const source = await syncFeishuBase(base.id); await Promise.all([loadFeishuBases(), loadOperations(), loadDashboard()]); syncMessage.value = `飞书多维表格“${source.baseName} / ${source.tableName}”已同步` } catch (exception) { error.value = exception.message; await loadOperations() } finally { feishuSaving.value = false } }
async function refreshFeishuBase() { if (!selectedFeishuBase.value) return; feishuSaving.value = true; error.value = ''; try { await syncFeishuBase(selectedFeishuBase.value.source.id); await Promise.all([loadFeishuBases(), openFeishuBase(selectedFeishuBase.value.source.id), loadOperations(), loadDashboard()]) } catch (exception) { error.value = exception.message; await loadOperations() } finally { feishuSaving.value = false } }
async function removeFeishuBase(source) {
  const confirmed = window.confirm(`确认从本系统删除“${source.baseName} / ${source.tableName}”吗？\n已入库记录及其关联会话、消息和问题整理数据将一并永久删除；飞书原表不会被删除。`)
  if (!confirmed) return
  feishuSaving.value = true; error.value = ''
  try {
    const result = await deleteFeishuBase(source.id)
    selectedFeishuBase.value = null
    await Promise.all([loadFeishuBases(), loadDashboard(), loadSessions(), loadQuestions()])
    window.alert(`删除完成：${result.deletedRecordCount} 条飞书记录，${result.deletedSessionCount} 条关联会话。`)
  } catch (exception) { error.value = exception.message } finally { feishuSaving.value = false }
}
const selectPromptTemplate = template => { promptSettings.value = { ...template }; promptMessage.value = '' }
async function loadPromptSettings(preferredId = null) {
  promptTemplates.value = await getPromptTemplates()
  const selected = promptTemplates.value.find(item => item.id === preferredId) || promptTemplates.value.find(item => item.active) || promptTemplates.value[0]
  if (selected) selectPromptTemplate(selected)
}
function newPromptTemplate() {
  const source = promptTemplates.value.find(item => item.active) || promptTemplates.value[0] || {}
  promptSettings.value = { id: null, templateName: '', description: '', coreQuestionPrompt: source.coreQuestionPrompt || '', standardQaPrompt: source.standardQaPrompt || '', retryPrompt: source.retryPrompt || '', version: '新模板', active: false }
  promptMessage.value = ''
}
async function savePrompts() {
  promptSaving.value = true; error.value = ''; promptMessage.value = ''
  try {
    const saved = promptSettings.value.id ? await updatePromptTemplate(promptSettings.value.id, promptSettings.value) : await createPromptTemplate(promptSettings.value)
    await loadPromptSettings(saved.id); promptMessage.value = '模板已保存；点击“设为当前模板”后用于问题整理'
  }
  catch (exception) { error.value = exception.message }
  finally { promptSaving.value = false }
}
async function activatePrompt() {
  if (!promptSettings.value.id) return
  promptSaving.value = true; error.value = ''
  try { const active = await activatePromptTemplate(promptSettings.value.id); await loadPromptSettings(active.id); promptMessage.value = `已启用 ${active.templateName}，后续问题整理使用 ${active.version}` }
  catch (exception) { error.value = exception.message }
  finally { promptSaving.value = false }
}
async function loadSessions() {
  const result = await getSessions(sessionPage.value, 20, sessionFilters.value)
  sessions.value = result.content || []
  sessionTotal.value = result.page?.totalElements ?? 0
  sessionPages.value = result.page?.totalPages ?? 0
  sessionJumpPage.value = sessionPage.value + 1
}
async function applySessionFilters() { sessionPage.value = 0; await loadSessions() }
async function resetSessionFilters() { sessionFilters.value = { gameProject: '', validity: '', keyword: '' }; await applySessionFilters() }
async function loadTickets() {
  const result = await getTickets(ticketPage.value, 20)
  tickets.value = result.content || []; ticketTotal.value = result.page?.totalElements ?? 0; ticketPages.value = result.page?.totalPages ?? 0
  ticketJumpPage.value = ticketPage.value + 1
}
async function openTicket(id, page = 0) {
  loading.value = true; error.value = ''
  try {
    ticketSessionPage.value = page
    selectedTicket.value = await getTicketDetail(id, page, 20)
  } catch (exception) { error.value = exception.message }
  finally { loading.value = false }
}
async function changeTicketSessionPage(offset) {
  await openTicket(selectedTicket.value.ticket.id, ticketSessionPage.value + offset)
}
async function reviewAssociation(session, accepted) {
  if (!selectedTicket.value || loading.value) return
  loading.value = true; error.value = ''
  try {
    await reviewTicketLink(session.linkId, accepted)
    await openTicket(selectedTicket.value.ticket.id, ticketSessionPage.value)
  } catch (exception) { error.value = exception.message }
  finally { loading.value = false }
}
async function loadQuestions() {
  const result = await getQuestions(questionPage.value, 20, questionProject.value)
  questions.value = result.content || []; questionTotal.value = result.totalElements || 0; questionPages.value = result.totalPages || 0
}
async function selectQuestionProject(project) { questionProject.value = project; questionPage.value = 0; selectedQuestion.value = null; await loadQuestions() }
async function openQuestion(id, page = 0) {
  loading.value = true; error.value = ''
  try {
    questionSessionPage.value = page
    selectedQuestion.value = await getQuestionDetail(id, page, 20)
    const question = selectedQuestion.value.question
    questionEdit.value = { categoryPath: question.categoryPath, standardQuestion: question.standardQuestion, standardAnswer: question.standardAnswer }
    questionEditMessage.value = ''
  } catch (exception) { error.value = exception.message }
  finally { loading.value = false }
}
async function saveQuestion() {
  if (!selectedQuestion.value || questionSaving.value) return
  questionSaving.value = true; error.value = ''; questionEditMessage.value = ''
  try {
    await updateQuestion(selectedQuestion.value.question.id, questionEdit.value)
    await Promise.all([openQuestion(selectedQuestion.value.question.id, questionSessionPage.value), loadQuestions(), loadDashboard()])
    questionEditMessage.value = '问题簇已保存入库'
  } catch (exception) { error.value = exception.message }
  finally { questionSaving.value = false }
}
async function changeQuestionSessionPage(offset) {
  await openQuestion(selectedQuestion.value.question.id, questionSessionPage.value + offset)
}
async function changePage(type, offset) {
  if (type === 'ticket') { ticketPage.value += offset; await loadTickets() }
  else { questionPage.value += offset; await loadQuestions() }
}
async function goToListPage(type, requestedPage) {
  const totalPages = type === 'session' ? sessionPages.value : ticketPages.value
  if (totalPages <= 0) return
  const page = Math.min(Math.max(Math.trunc(Number(requestedPage) || 1), 1), totalPages) - 1
  if (type === 'session') {
    sessionPage.value = page
    await loadSessions()
  } else {
    ticketPage.value = page
    await loadTickets()
  }
}
async function runClassification() {
  if (classifying.value) return
  const scope = questionProject.value || '全部项目'
  classifying.value = true; error.value = ''; classifyMessage.value = `正在整理：${scope}…`
  try {
    const result = await classifyQuestions(20, questionProject.value)
    classifyMessage.value = `${scope}：已处理当前范围全部有效数据，整理 ${result.classifiedCount} 个问题片段，新建 ${result.newClusterCount} 个问题簇`
    sessionProjects.value = await getSessionProjects()
    await loadQuestions()
  } catch (exception) { error.value = exception.message; classifyMessage.value = '' }
  finally { classifying.value = false }
}
async function exportCurrentQuestions() {
  if (exportingQuestions.value) return
  exportingQuestions.value = true; error.value = ''
  try {
    const blob = await exportQuestionsMarkdown(questionProject.value)
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `${(questionProject.value || '全部项目').replace(/[\\/:*?"<>|]/g, '_')}-SOP问题库.md`
    document.body.appendChild(link); link.click(); link.remove(); URL.revokeObjectURL(url)
  } catch (exception) { error.value = exception.message }
  finally { exportingQuestions.value = false }
}
async function changeSessionPage(offset) {
  sessionPage.value += offset
  await loadSessions()
}
async function openSession(id) {
  loading.value = true; error.value = ''
  try {
    selectedSession.value = await getSessionDetail(id)
    const item = selectedSession.value.session
    sessionEdit.value = { resolvedStateTitle: item.resolvedStateTitle || '', resolvedStateName: item.resolvedStateName || '', resolvedStateValue: item.resolvedStateValue || '' }
  } catch (exception) { error.value = exception.message }
  finally { loading.value = false }
}
async function saveSession() {
  if (!selectedSession.value) return
  loading.value = true; error.value = ''
  try {
    await updateSession(selectedSession.value.session.id, sessionEdit.value)
    await Promise.all([openSession(selectedSession.value.session.id), loadSessions()])
  } catch (exception) { error.value = exception.message }
  finally { loading.value = false }
}
async function runSync(type) {
  if (syncing.value === type) return
  syncing.value = type; error.value = ''; syncMessage.value = ''
  const payload = {}
  if (type === 'SESSION') {
    if (!Array.isArray(syncRange.value) || syncRange.value.length !== 2) { error.value = '请先选择完整的同步时间范围'; syncing.value = ''; return }
    Object.assign(payload, { startTime: toLocalInput(syncRange.value[0]), endTime: toLocalInput(syncRange.value[1]) })
  } else if (type === 'TICKET') {
    const startPage = Number(ticketSyncPages.value.startPage)
    const endPage = Number(ticketSyncPages.value.endPage)
    if (!Number.isInteger(startPage) || !Number.isInteger(endPage) || startPage < 1 || endPage < 1) { error.value = '工单开始页和结束页必须是大于 0 的整数'; syncing.value = ''; return }
    if (startPage > endPage) { error.value = '工单开始页不能大于结束页'; syncing.value = ''; return }
    Object.assign(payload, { startPage, endPage })
  }
  try {
    syncMessage.value = type === 'SESSION' ? '全量会话同步已启动，系统将自动翻页并同步全部详情…' : `正在同步第 ${ticketSyncPages.value.startPage}–${ticketSyncPages.value.endPage} 页工单…`
    const result = type === 'SESSION' ? await syncSessions(payload) : await syncTickets(payload)
    syncMessage.value = `任务 #${result.batchId} 已完成，本次处理 ${result.totalCount} 条`
    await loadOperations()
  } catch (exception) { error.value = exception.message }
  finally { syncing.value = '' }
}
async function runPendingSessionSync() {
  if (syncing.value) return
  syncing.value = 'SESSION_PENDING'; error.value = ''; syncMessage.value = '正在同步所有未判定对话详情…'
  try {
    const result = await syncPendingSessions()
    syncMessage.value = `未判定对话同步完成，本次处理 ${result.totalCount} 条`
    await Promise.all([loadOperations(), loadSessions(), loadDashboard()])
  } catch (exception) { error.value = exception.message; syncMessage.value = '' }
  finally { syncing.value = '' }
}
async function load() {
  loading.value = true; error.value = ''
  try {
    if (activeTab.value === 'dashboard') await loadDashboard()
    else if (activeTab.value === 'operations') await loadOperations()
    else if (activeTab.value === 'sessions') await loadSessions()
    else if (activeTab.value === 'tickets') await loadTickets()
    else if (activeTab.value === 'feishu') await loadFeishuBases()
    else if (activeTab.value === 'questions') await loadQuestions()
    else await loadPromptSettings()
  }
  catch (exception) { error.value = exception.message }
  finally { loading.value = false }
}
onMounted(async () => {
  try {
    sessionProjects.value = await getSessionProjects()
    await Promise.all([loadDashboard(), loadOperations(), loadSessions(), loadTickets(), loadQuestions(), loadPromptSettings(), loadFeishuBases()])
  } catch (exception) { error.value = exception.message }
})
</script>

<template>
  <div class="app-shell">
    <aside class="sidebar">
      <div class="brand-mark"><b>S</b><div><strong>SOP 沉淀</strong><small>数据工作台</small></div></div>
      <nav class="side-nav">
        <button :class="{ active: activeTab === 'dashboard' }" @click="switchTab('dashboard')"><span class="nav-icon">▦</span><span>数据看板</span></button>
        <button :class="{ active: activeTab === 'operations' }" @click="switchTab('operations')"><span class="nav-icon">⇄</span><span>数据操作</span></button>
        <button :class="{ active: activeTab === 'sessions' }" @click="switchTab('sessions')"><span class="nav-icon">☷</span><span>会话列表</span></button>
        <button :class="{ active: activeTab === 'tickets' }" @click="switchTab('tickets')"><span class="nav-icon">▤</span><span>Udesk工单</span></button>
        <button :class="{ active: activeTab === 'feishu' }" @click="switchTab('feishu')"><span class="nav-icon">▦</span><span>飞书工单</span></button>
        <button :class="{ active: activeTab === 'questions' }" @click="switchTab('questions')"><span class="nav-icon">?</span><span>问题列表</span></button>
        <button :class="{ active: activeTab === 'prompts' }" @click="switchTab('prompts')"><span class="nav-icon">✎</span><span>Prompt 设置</span></button>
      </nav>
      <div class="sidebar-foot"><i></i><span>数据服务运行中</span></div>
    </aside>

    <main class="page-shell">
      <header class="page-header">
        <div><p class="eyebrow">SOP SEDIMENT</p><h1>{{ pageInfo[0] }}</h1><p class="subtitle">{{ pageInfo[1] }}</p></div>
        <button class="refresh-button" :disabled="loading" @click="load">{{ loading ? '加载中…' : '刷新数据' }}</button>
      </header>
      <p v-if="error" class="error-banner">{{ error }}</p>

      <template v-if="activeTab === 'dashboard'">
        <section class="metric-grid">
          <article class="metric-card"><span>详情同步率</span><strong>{{ overview.quality?.detailSyncRate || 0 }}%</strong><small>已有消息详情的会话 / 全部会话</small></article>
          <article class="metric-card"><span>双方消息完整率</span><strong>{{ overview.quality?.twoSidedRate || 0 }}%</strong><small>同时包含客户与客服消息 / 已同步详情</small></article>
          <article class="metric-card success-card"><span>问题提取覆盖率</span><strong>{{ overview.quality?.questionExtractionRate || 0 }}%</strong><small>已提取有效问题的会话 / 有效会话</small></article>
          <article class="metric-card rate-card"><span>会话有效率</span><strong>{{ overview.validRate || 0 }}%</strong><small>不含重复会话与待判定会话</small><div class="rate-track"><i :style="{ width: `${overview.validRate || 0}%` }"></i></div></article>
        </section>
        <section class="panel source-overview-panel"><div class="panel-heading"><div><span class="section-index">SOURCE</span><h2>核心数据接入概览</h2></div><small>当前数据库累计沉淀量</small></div><div class="source-overview-grid"><article><header><span>会话数据</span><b>UDESK IM</b></header><strong>{{ formatNumber(overview.sources?.sessions?.totalCount) }}</strong><small>已同步会话</small><dl><div><dt>有效会话</dt><dd>{{ formatNumber(overview.sources?.sessions?.validCount) }}</dd></div><div><dt>无效会话</dt><dd>{{ formatNumber(overview.sources?.sessions?.invalidCount) }}</dd></div><div><dt>待判定</dt><dd>{{ formatNumber(overview.sources?.sessions?.pendingCount) }}</dd></div></dl></article><article><header><span>Udesk 工单</span><b>UDESK TICKET</b></header><strong>{{ formatNumber(overview.sources?.udeskTickets?.totalCount) }}</strong><small>已同步工单</small><dl><div><dt>已关闭</dt><dd>{{ formatNumber(overview.sources?.udeskTickets?.closedCount) }}</dd></div><div><dt>处理中</dt><dd>{{ formatNumber(overview.sources?.udeskTickets?.openCount) }}</dd></div><div><dt>关联会话</dt><dd>{{ formatNumber(overview.sources?.udeskTickets?.linkedSessionCount) }}</dd></div></dl></article><article><header><span>飞书多维表格</span><b>FEISHU BASE</b></header><strong>{{ formatNumber(overview.sources?.feishuTickets?.totalCount) }}</strong><small>已同步记录</small><dl><div><dt>关联会话</dt><dd>{{ formatNumber(overview.sources?.feishuTickets?.linkedSessionCount) }}</dd></div><div><dt>有风险描述</dt><dd>{{ formatNumber(overview.sources?.feishuTickets?.withDescriptionCount) }}</dd></div><div><dt>风险类型</dt><dd>{{ formatNumber(overview.sources?.feishuTickets?.riskTypeCount) }}</dd></div></dl></article></div></section>
        <section class="panel question-overview-panel"><div class="panel-heading"><div><span class="section-index">SOP</span><h2>问题沉淀成效</h2></div><small>有效问题：已有明确答案且无需人工补充</small></div><div class="question-metric-grid"><div><span>游戏项目</span><b>{{ formatNumber(questionOverview.summary.projectCount) }}</b></div><div><span>问题总数</span><b>{{ formatNumber(questionOverview.summary.totalQuestions) }}</b></div><div class="effective"><span>有效问题</span><b>{{ formatNumber(questionOverview.summary.effectiveQuestions) }}</b></div><div class="pending"><span>待补充问题</span><b>{{ formatNumber(questionOverview.summary.pendingQuestions) }}</b></div><div><span>覆盖会话</span><b>{{ formatNumber(questionOverview.summary.coveredSessions) }}</b></div><div><span>问题有效率</span><b>{{ questionOverview.summary.effectiveRate || 0 }}%</b></div></div></section>
        <section class="panel project-question-panel"><div class="panel-heading"><div><span class="section-index">GAME</span><h2>各游戏问题指标</h2></div><small>按问题数量倒序</small></div><div class="table-wrap"><table class="project-metric-table"><thead><tr><th>游戏项目</th><th>问题总数</th><th>有效问题</th><th>待补充</th><th>咨询分类</th><th>覆盖会话</th><th>有效率</th></tr></thead><tbody><tr v-for="project in questionOverview.projects" :key="project.projectName"><td><b>{{ project.projectName }}</b></td><td>{{ formatNumber(project.totalQuestions) }}</td><td class="success-text">{{ formatNumber(project.effectiveQuestions) }}</td><td class="danger-text">{{ formatNumber(project.pendingQuestions) }}</td><td>{{ formatNumber(project.categoryCount) }}</td><td>{{ formatNumber(project.coveredSessions) }}</td><td><span class="project-rate"><i :style="{ width: `${project.effectiveRate || 0}%` }"></i></span><b>{{ project.effectiveRate || 0 }}%</b></td></tr><tr v-if="!questionOverview.projects.length"><td colspan="7" class="empty-cell">尚未生成问题数据</td></tr></tbody></table></div></section>
        <section class="panel cleaning-overview"><div class="panel-heading"><div><span class="section-index">CLEAN</span><h2>会话清洗质量</h2></div><small>问题片段质量评分</small></div><div class="cleaning-metrics"><div><span>清洗片段</span><b>{{ formatNumber(cleaningOverview.totalCount) }}</b></div><div><span>高质量</span><b>{{ formatNumber(cleaningOverview.eligibleCount) }}</b></div><div><span>待确认</span><b>{{ formatNumber(cleaningOverview.candidateCount) }}</b></div><div><span>知识缺口</span><b>{{ formatNumber(cleaningOverview.knowledgeGapCount) }}</b></div><div><span>无效片段</span><b>{{ formatNumber(cleaningOverview.invalidCount) }}</b></div><div><span>平均质量分</span><b>{{ cleaningOverview.averageScore || 0 }}</b></div></div></section>
      </template>

      <template v-else-if="activeTab === 'operations'">
        <p v-if="syncMessage" class="success-banner">{{ syncMessage }}</p>
        <section class="step-grid">
          <article v-for="step in stepCards" :key="step.key" class="step-card">
            <div class="step-top"><span>{{ step.index }}</span><i :class="['status-dot', (step.latest?.status || 'EMPTY').toLowerCase()]"></i></div><h2>{{ step.name }}</h2><p>{{ step.description }}</p>
            <label v-if="step.key === 'SESSION'" class="range-field operation-field"><span>同步时间范围</span><DatePicker v-model:value="syncRange" type="datetime" range :shortcuts="dateShortcuts" :disabled-date="disableFutureDate" :clearable="false" :editable="false" confirm confirm-text="确定" separator="至" format="YYYY-MM-DD HH:mm" lang="zh-cn" placeholder="请选择开始和结束时间" popup-class="sync-date-popup" /></label>
            <div v-else-if="step.key === 'TICKET'" class="ticket-page-range operation-field"><label><span>开始页</span><input v-model.number="ticketSyncPages.startPage" type="number" min="1" step="1"></label><i>至</i><label><span>结束页</span><input v-model.number="ticketSyncPages.endPage" type="number" min="1" step="1"></label><small>每页 100 条</small></div>
            <div v-else class="feishu-operation operation-field"><label><span>飞书多维表格 URL</span><input v-model.trim="feishuUrl" placeholder="https://xxx.feishu.cn/base/... 或 /wiki/..." @keyup.enter="createFeishuBase"></label><div v-if="feishuBases.length" class="feishu-sync-list"><button v-for="base in feishuBases" :key="base.id" type="button" :disabled="feishuSaving" @click="syncOperationFeishuBase(base)">同步 {{ base.baseName }} / {{ base.tableName }}</button></div><small v-else>粘贴链接完成首次接入和数据导入</small></div>
            <dl><div><dt>最近同步</dt><dd>{{ formatTime(step.latest?.createdAt) }}</dd></div><div><dt>同步数量</dt><dd>{{ formatNumber(step.latest?.totalCount) }}</dd></div><div><dt>执行状态</dt><dd><span :class="['status-pill', (step.latest?.status || 'EMPTY').toLowerCase()]">{{ statusText(step.latest?.status) }}</span></dd></div></dl>
            <button v-if="step.key !== 'REPORT'" type="button" class="sync-button" :disabled="Boolean(syncing)" @click.stop="runSync(step.key)">{{ syncing === step.key ? '同步中，请稍候…' : '立即同步' }}</button>
            <button v-if="step.key === 'SESSION'" type="button" class="pending-sync-button" :disabled="Boolean(syncing)" @click.stop="runPendingSessionSync">{{ syncing === 'SESSION_PENDING' ? '同步未判定对话中…' : '同步未判定对话' }}</button>
            <button v-if="step.key === 'REPORT'" type="button" class="sync-button" :disabled="feishuSaving || !feishuUrl" @click="createFeishuBase">{{ feishuSaving ? '导入中，请稍候…' : '接入并同步' }}</button>
          </article>
        </section>
        <section class="panel records-panel operation-panel"><div class="panel-heading task-record-heading"><div><span class="section-index">TASK</span><h2>同步任务记录</h2></div><label class="task-step-filter"><span>任务步骤</span><select v-model="batchStepFilter"><option value="">全部任务</option><option value="SESSION">同步会话</option><option value="TICKET">同步 Udesk 工单</option><option value="REPORT">同步飞书多维表格</option></select></label></div><div class="table-wrap"><table class="task-table"><thead><tr><th>任务步骤</th><th>执行参数</th><th>同步开始</th><th>同步结束</th><th>本次处理</th><th>源数据总量</th><th>成功</th><th>无效/失败</th><th>状态</th></tr></thead><tbody><tr v-for="batch in filteredBatches" :key="batch.id"><td><b>{{ batchStepName(batch.dataType) }}</b><small>{{ batch.source }}</small></td><td class="task-parameters">{{ formatExecutionParameters(batch.executionParameters) }}</td><td>{{ formatTime(batch.createdAt) }}</td><td>{{ formatTime(batch.completedAt) }}</td><td>{{ formatNumber(batch.totalCount) }}</td><td>{{ batch.sourceTotal == null ? '-' : formatNumber(batch.sourceTotal) }}</td><td class="success-text">{{ formatNumber(batch.successCount) }}</td><td class="danger-text">{{ formatNumber(batch.invalidCount) }}</td><td><span :class="['status-pill', batch.status.toLowerCase()]">{{ statusText(batch.status) }}</span></td></tr><tr v-if="!filteredBatches.length"><td colspan="9" class="empty-cell">{{ batchStepFilter ? '当前任务步骤暂无记录' : '暂无同步任务' }}</td></tr></tbody></table></div></section>
      </template>

      <template v-else-if="activeTab === 'sessions'">
        <section class="panel list-filter-bar">
          <label><span>游戏项目</span><select v-model="sessionFilters.gameProject"><option value="">全部项目</option><option v-for="project in sessionProjects" :key="project" :value="project">{{ project }}</option></select></label>
          <label><span>对话有效性</span><select v-model="sessionFilters.validity"><option value="">全部</option><option value="VALID">有效对话</option><option value="INVALID">无效对话</option><option value="PENDING">待判定</option></select></label>
          <label class="keyword-filter"><span>搜索会话</span><input v-model.trim="sessionFilters.keyword" placeholder="会话 ID、客户或客服" @keyup.enter="applySessionFilters"></label>
          <button class="filter-primary" @click="applySessionFilters">查询</button><button class="filter-reset" @click="resetSessionFilters">重置</button>
        </section>
        <section class="panel session-panel">
          <div class="panel-heading"><div><span class="section-index">SESSION</span><h2>会话列表</h2></div><small>按会话开始时间倒序</small></div>
          <div class="table-wrap"><table class="session-table"><thead><tr><th>会话 / 子会话 ID</th><th>游戏项目</th><th>客户</th><th>客服</th><th>开始时间</th><th>对话有效性</th><th>消息</th><th>工单</th><th>操作</th></tr></thead><tbody>
            <tr v-for="session in sessions" :key="session.id"><td><b>{{ session.sessionId }}</b><small>{{ session.subSessionId }}</small></td><td><span class="category-path session-project">{{ session.gameProject || '待分类' }}</span></td><td>{{ session.customerName || '-' }}</td><td>{{ session.agentNickName || '-' }}</td><td>{{ formatTime(session.createdAt) }}</td><td><span :class="['validity-pill', session.validConversation === true ? 'valid' : session.validConversation === false ? 'invalid' : 'pending']">{{ session.validConversation === true ? '有效对话' : session.validConversation === false ? '无效对话' : '待判定' }}</span></td><td><span :class="['detail-state', { ready: session.detailSynced }]">{{ session.detailSynced ? `${session.messageCount} 条` : '无详情' }}</span></td><td>{{ session.ticketNum || 0 }}</td><td><div class="row-actions"><button @click="openSession(session.id)">查看</button></div></td></tr>
            <tr v-if="!sessions.length"><td colspan="9" class="empty-cell">暂无已同步会话</td></tr>
          </tbody></table></div><footer class="pagination"><span>第 {{ sessionPage + 1 }} / {{ Math.max(sessionPages, 1) }} 页</span><div class="pagination-actions"><button :disabled="sessionPage === 0" @click="goToListPage('session', 1)">首页</button><button :disabled="sessionPage === 0" @click="changeSessionPage(-1)">上一页</button><label class="page-jump"><span>跳至</span><input v-model.number="sessionJumpPage" type="number" min="1" :max="Math.max(sessionPages, 1)" @keyup.enter="goToListPage('session', sessionJumpPage)"><span>页</span><button :disabled="sessionPages <= 0" @click="goToListPage('session', sessionJumpPage)">跳转</button></label><button :disabled="sessionPage + 1 >= sessionPages" @click="changeSessionPage(1)">下一页</button><button :disabled="sessionPage + 1 >= sessionPages" @click="goToListPage('session', sessionPages)">末页</button></div></footer>
        </section>

      </template>

      <template v-else-if="activeTab === 'tickets'">
        <section v-if="!selectedTicket" class="panel session-panel">
          <div class="panel-heading"><div><span class="section-index">TICKET</span><h2>已同步工单</h2></div><small>按创建时间倒序</small></div>
          <div class="table-wrap"><table class="business-table ticket-table"><thead><tr><th>工单编号</th><th>绑定会话 ID</th><th>标题与内容</th><th>客服组</th><th>最后处理人</th><th>状态</th><th>创建时间</th><th>操作</th></tr></thead><tbody>
            <tr v-for="ticket in tickets" :key="ticket.id" class="clickable-row" @click="openTicket(ticket.id)"><td><b>#{{ ticket.ticketId }}</b><small>{{ ticket.platform || '-' }}</small></td><td class="ticket-session-ids"><template v-if="ticket.sessionIds?.length"><b v-for="sessionId in ticket.sessionIds" :key="sessionId">{{ sessionId }}</b></template><span v-else>未绑定</span></td><td class="content-column"><b>{{ ticket.subject || '无标题' }}</b><small>{{ ticket.content || '无内容' }}</small></td><td>{{ ticket.userGroupName || '-' }}</td><td>{{ ticket.repliedBy || ticket.assignee || '-' }}</td><td><span :class="['status-pill', ticket.status === 'closed' ? 'success' : 'processing']">{{ ticket.status === 'closed' ? '已关闭' : '处理中' }}</span></td><td>{{ formatTime(ticket.createdAt) }}</td><td><div class="row-actions"><button @click.stop="openTicket(ticket.id)">查看</button></div></td></tr>
            <tr v-if="!tickets.length"><td colspan="8" class="empty-cell">暂无已同步工单</td></tr>
          </tbody></table></div><footer class="pagination"><span>第 {{ ticketPage + 1 }} / {{ Math.max(ticketPages, 1) }} 页</span><div class="pagination-actions"><button :disabled="ticketPage === 0" @click="goToListPage('ticket', 1)">首页</button><button :disabled="ticketPage === 0" @click="changePage('ticket', -1)">上一页</button><label class="page-jump"><span>跳至</span><input v-model.number="ticketJumpPage" type="number" min="1" :max="Math.max(ticketPages, 1)" @keyup.enter="goToListPage('ticket', ticketJumpPage)"><span>页</span><button :disabled="ticketPages <= 0" @click="goToListPage('ticket', ticketJumpPage)">跳转</button></label><button :disabled="ticketPage + 1 >= ticketPages" @click="changePage('ticket', 1)">下一页</button><button :disabled="ticketPage + 1 >= ticketPages" @click="goToListPage('ticket', ticketPages)">末页</button></div></footer>
        </section>
        <section v-else class="ticket-detail-page">
          <button class="question-back" @click="selectedTicket = null">← 返回工单列表</button>
          <article class="panel ticket-detail-head"><div><span>UDESK 工单 #{{ selectedTicket.ticket.ticketId }}</span><h2>{{ selectedTicket.ticket.subject || '无标题' }}</h2><p>{{ selectedTicket.ticket.content || '无内容' }}</p></div><span :class="['status-pill', selectedTicket.ticket.status === 'closed' ? 'success' : 'processing']">{{ selectedTicket.ticket.status === 'closed' ? '已关闭' : '处理中' }}</span></article>
          <section class="panel ticket-meta"><div class="panel-heading"><div><span class="section-index">DETAIL</span><h2>工单详情</h2></div></div><dl><div><dt>提交用户</dt><dd>{{ selectedTicket.ticket.userName || '-' }}</dd></div><div><dt>联系方式</dt><dd>{{ selectedTicket.ticket.userCellphone || selectedTicket.ticket.userEmail || '-' }}</dd></div><div><dt>来源</dt><dd>{{ selectedTicket.ticket.platform || '-' }}</dd></div><div><dt>优先级</dt><dd>{{ selectedTicket.ticket.priority || '-' }}</dd></div><div><dt>受理客服组</dt><dd>{{ selectedTicket.ticket.userGroupName || '-' }}</dd></div><div><dt>处理人</dt><dd>{{ selectedTicket.ticket.assignee || '-' }}</dd></div><div><dt>最后回复人</dt><dd>{{ selectedTicket.ticket.repliedBy || '-' }}</dd></div><div><dt>解决时间</dt><dd>{{ formatTime(selectedTicket.ticket.solvingAt) }}</dd></div><div><dt>创建时间</dt><dd>{{ formatTime(selectedTicket.ticket.createdAt) }}</dd></div><div><dt>更新时间</dt><dd>{{ formatTime(selectedTicket.ticket.updatedAt) }}</dd></div></dl><details><summary>自定义字段</summary><pre>{{ formatJson(selectedTicket.ticket.customFields) }}</pre></details></section>
          <section class="panel session-panel linked-session-panel"><div class="panel-heading"><div><span class="section-index">SESSIONS</span><h2>关联会话核验</h2></div><small>只有强关联会进入问题答案证据</small></div><div class="table-wrap"><table class="session-table"><thead><tr><th>会话 / 子会话 ID</th><th>客户</th><th>客服</th><th>关联依据</th><th>可信度</th><th>关联状态</th><th>操作</th></tr></thead><tbody><tr v-for="session in selectedTicket.sessions" :key="session.linkId"><td><b>{{ session.sessionId }}</b><small>{{ session.subSessionId }}</small></td><td>{{ session.customerName || '-' }}</td><td>{{ session.agentNickName || '-' }}</td><td>{{ session.relationType === 'TICKET_IDS_EXACT' ? '会话 ticket_ids 精确匹配' : session.relationType }}</td><td><b>{{ session.confidenceScore }}%</b></td><td><span :class="['validity-pill', session.associationStatus === 'STRONG' ? 'valid' : 'invalid']">{{ session.associationStatus === 'STRONG' ? (session.verified ? '强关联·已确认' : '强关联') : '已排除' }}</span></td><td><div class="row-actions"><button @click="openSession(session.id)">查看</button><button v-if="session.associationStatus === 'STRONG'" class="association-reject" @click="reviewAssociation(session, false)">排除关联</button><button v-else @click="reviewAssociation(session, true)">恢复关联</button></div></td></tr><tr v-if="!selectedTicket.sessions.length"><td colspan="7" class="empty-cell">当前工单没有关联会话</td></tr></tbody></table></div><footer class="pagination"><span>第 {{ ticketSessionPage + 1 }} / {{ Math.max(selectedTicket.totalPages, 1) }} 页</span><div><button :disabled="ticketSessionPage === 0" @click="changeTicketSessionPage(-1)">上一页</button><button :disabled="ticketSessionPage + 1 >= selectedTicket.totalPages" @click="changeTicketSessionPage(1)">下一页</button></div></footer></section>
        </section>
      </template>

      <template v-else-if="activeTab === 'feishu'">
        <section v-if="!selectedFeishuBase" class="panel feishu-view-note"><div><span class="section-index">FEISHU TICKET</span><h2>已接入的飞书多维表格</h2><p>新增接入和同步请前往“数据操作”；本页用于查看已入库的表格及工单记录。</p></div><button class="filter-primary" @click="switchTab('operations')">前往数据操作</button></section>
        <section v-if="!selectedFeishuBase" class="feishu-base-grid"><article v-for="base in feishuBases" :key="base.id" class="panel feishu-base-card" @click="openFeishuBase(base.id)"><header><div><span>{{ base.baseName }}</span><h2>{{ base.tableName }}</h2></div><b :class="base.syncStatus.toLowerCase()">{{ base.syncStatus === 'SUCCESS' ? '同步成功' : base.syncStatus === 'FAILED' ? '同步失败' : '待同步' }}</b></header><strong>{{ formatNumber(base.recordCount) }}</strong><small>已入库记录</small><footer><span>最近同步 {{ formatTime(base.lastSyncedAt) }}</span><div class="feishu-card-actions"><button @click.stop="openFeishuBase(base.id)">查看数据</button><button class="delete-base-button" :disabled="feishuSaving" @click.stop="removeFeishuBase(base)">删除</button></div></footer></article><div v-if="!feishuBases.length" class="panel empty-state">尚未接入飞书多维表格</div></section>
        <section v-else class="feishu-detail-page"><button class="question-back" @click="selectedFeishuBase = null">← 返回多维表格列表</button><article class="panel feishu-detail-head"><div><span>{{ selectedFeishuBase.source.baseName }}</span><h2>{{ selectedFeishuBase.source.tableName }}</h2><a :href="selectedFeishuBase.source.sourceUrl" target="_blank" rel="noopener">打开飞书原表 ↗</a></div><div><strong>{{ formatNumber(selectedFeishuBase.source.recordCount) }}</strong><small>已同步记录</small><button class="filter-primary" :disabled="feishuSaving" @click="refreshFeishuBase">{{ feishuSaving ? '同步中…' : '重新同步' }}</button><button class="delete-base-button" :disabled="feishuSaving" @click="removeFeishuBase(selectedFeishuBase.source)">删除接入</button></div></article><section class="panel"><div class="panel-heading"><div><span class="section-index">RECORDS</span><h2>飞书多维表格记录</h2></div><small>仅咨询路径为 udesk 且对话ID 为 #h... 时关联会话</small></div><div class="table-wrap"><table class="feishu-ticket-table"><thead><tr><th>报备时间</th><th>风险类型</th><th>咨询路径</th><th>对话ID</th><th>游戏ID</th><th>累充</th><th>风险描述</th><th>关联状态</th><th>操作</th></tr></thead><tbody><tr v-for="report in selectedFeishuBase.reports" :key="report.id"><td>{{ formatTime(report.reportedAt) }}</td><td><b>{{ report.riskType || '-' }}</b></td><td>{{ report.consultationPath || '-' }}</td><td><b>{{ report.dialogueId || '-' }}</b><small>{{ report.sessionId || (report.consultationPath?.toLowerCase() === 'udesk' ? '格式无效' : '非 Udesk') }}</small></td><td>{{ report.gameId || '-' }}</td><td>{{ report.cumulativeRecharge == null ? '-' : formatNumber(report.cumulativeRecharge) }}</td><td class="content-column">{{ report.riskDescription || '未填写' }}</td><td><span :class="['validity-pill', report.sessionPk ? 'valid' : 'invalid']">{{ report.sessionPk ? '已关联会话' : '未找到会话' }}</span></td><td><button class="question-detail-button" :disabled="!report.sessionPk" @click="openSession(report.sessionPk)">查看对话</button></td></tr><tr v-if="!selectedFeishuBase.reports.length"><td colspan="9" class="empty-cell">当前飞书多维表格暂无记录</td></tr></tbody></table></div></section></section>
      </template>

      <template v-else-if="activeTab === 'questions'">
        <section v-if="!selectedQuestion" class="project-tabs panel"><button :class="{ active: !questionProject }" @click="selectQuestionProject('')">全部项目</button><button v-for="project in sessionProjects" :key="project" :class="{ active: questionProject === project }" @click="selectQuestionProject(project)">{{ project }}</button></section>
        <section v-if="!selectedQuestion" class="question-toolbar panel"><div><h2>从完整服务链路整理标准问答</h2><p>当前范围：{{ questionProject || '全部项目' }}。会话、关联工单和服务小记将共同作为证据，并处理范围内全部有效数据。</p></div><div class="question-toolbar-actions"><button class="question-export-button" :disabled="exportingQuestions" @click="exportCurrentQuestions">{{ exportingQuestions ? '导出中…' : '导出当前范围 MD' }}</button><button class="sync-button" :disabled="classifying" @click="runClassification">{{ classifying ? '智能整理中…' : (questionProject ? `整理 ${questionProject}` : '整理全部项目') }}</button></div></section>
        <p v-if="classifyMessage" class="success-banner">{{ classifyMessage }}</p>
        <section v-if="!selectedQuestion" class="question-grid">
          <article v-for="question in questions" :key="question.id" class="question-card">
            <header><span>问题簇 #{{ question.id }}</span><b>{{ question.status === 'NEEDS_REVIEW' ? '待补充答案' : `${question.sessionCount} 个关联会话` }}</b></header>
            <div class="category-path">{{ question.categoryPath }}</div>
            <h2>{{ question.standardQuestion }}</h2>
            <div class="answer-block"><span>标准答案</span><p>{{ question.standardAnswer }}</p></div>
            <footer><div><span>代表会话</span><b>{{ question.representativeSessionId }}</b><small>{{ question.representativeCustomer || '匿名客户' }}</small></div><button class="question-detail-button" @click="openQuestion(question.id)">查看问题详情</button></footer>
          </article>
          <div v-if="!questions.length" class="panel empty-state">尚未生成问题簇，请先同步会话并开始智能整理</div>
        </section>
        <footer v-if="!selectedQuestion" class="pagination question-pagination"><span>第 {{ questionPage + 1 }} / {{ Math.max(questionPages, 1) }} 页</span><div><button :disabled="questionPage === 0" @click="changePage('question', -1)">上一页</button><button :disabled="questionPage + 1 >= questionPages" @click="changePage('question', 1)">下一页</button></div></footer>
        <section v-else class="question-detail-page">
          <button class="question-back" @click="selectedQuestion = null">← 返回问题列表</button>
          <article class="panel question-detail-head"><div><span>问题簇 #{{ selectedQuestion.question.id }}</span><h2>编辑问题簇</h2><p>修改分类、标准问题和答案后直接保存入库。</p></div><strong>{{ selectedQuestion.totalElements }}<small>关联会话</small></strong></article>
          <section class="panel question-edit-form"><label><span>分类路径</span><input v-model.trim="questionEdit.categoryPath" :placeholder="`${selectedQuestion.question.projectName}/咨询分类`"></label><label><span>标准问题</span><input v-model.trim="questionEdit.standardQuestion" placeholder="请输入标准问题"></label><label class="question-answer-field"><span>标准答案</span><textarea v-model.trim="questionEdit.standardAnswer" rows="5" placeholder="请输入可复用的标准答案"></textarea></label><div class="question-edit-actions"><small>{{ questionEditMessage }}</small><button class="sync-button" :disabled="questionSaving" @click="saveQuestion">{{ questionSaving ? '保存中…' : '保存入库' }}</button></div></section>
          <section class="panel session-panel"><div class="panel-heading"><div><span class="section-index">SESSIONS</span><h2>关联会话</h2></div><small>代表会话优先，其余按相似度排序</small></div><div class="table-wrap"><table class="session-table question-session-table"><thead><tr><th>会话 / 子会话 ID</th><th>客户</th><th>客服</th><th>提取问题</th><th>相似度</th><th>消息</th><th>开始时间</th><th>操作</th></tr></thead><tbody><tr v-for="session in selectedQuestion.sessions" :key="session.id"><td><b>{{ session.sessionId }}</b><small>{{ session.subSessionId }}</small><em v-if="session.representative">代表会话</em></td><td>{{ session.customerName || '-' }}</td><td>{{ session.agentNickName || '-' }}</td><td class="extracted-question">{{ session.extractedQuestion }}</td><td>{{ Math.round(session.similarity * 100) }}%</td><td>{{ session.messageCount }} 条</td><td>{{ formatTime(session.createdAt) }}</td><td><div class="row-actions"><button @click="openSession(session.id)">查看</button></div></td></tr><tr v-if="!selectedQuestion.sessions.length"><td colspan="8" class="empty-cell">暂无关联会话</td></tr></tbody></table></div><footer class="pagination"><span>第 {{ questionSessionPage + 1 }} / {{ Math.max(selectedQuestion.totalPages, 1) }} 页</span><div><button :disabled="questionSessionPage === 0" @click="changeQuestionSessionPage(-1)">上一页</button><button :disabled="questionSessionPage + 1 >= selectedQuestion.totalPages" @click="changeQuestionSessionPage(1)">下一页</button></div></footer></section>
        </section>
      </template>

      <template v-else>
        <p v-if="promptMessage" class="success-banner">{{ promptMessage }}</p>
        <section class="panel prompt-intro"><div><span class="section-index">PROMPT</span><h2>Prompt 模板库</h2><p>可保存多个模板；只有标记为“当前使用”的模板会在新问题整理任务中生效。</p></div><button class="sync-button prompt-new-button" @click="newPromptTemplate">＋ 新增模板</button></section>
        <div class="prompt-library-layout">
          <aside class="panel prompt-template-list"><button v-for="template in promptTemplates" :key="template.id" :class="{ selected: promptSettings.id === template.id }" @click="selectPromptTemplate(template)"><span><b>{{ template.templateName }}</b><small>{{ template.description || '未填写用途说明' }}</small></span><em v-if="template.active">当前使用</em><i v-else-if="template.systemDefault">系统默认</i></button></aside>
          <section class="prompt-edit-area">
            <div class="panel prompt-edit-toolbar"><div><span>{{ promptSettings.id ? '编辑模板' : '新增模板' }}</span><strong>{{ promptSettings.templateName || '未命名模板' }}</strong></div><div class="prompt-actions"><button class="filter-reset" :disabled="promptSaving" @click="loadPromptSettings(promptSettings.id)">放弃修改</button><button v-if="promptSettings.id && !promptSettings.active" class="filter-primary" :disabled="promptSaving" @click="activatePrompt">设为当前模板</button><button class="sync-button" :disabled="promptSaving" @click="savePrompts">{{ promptSaving ? '保存中…' : (promptSettings.id ? '保存修改' : '创建模板') }}</button></div></div>
            <section class="panel prompt-basic-fields"><label><span>模板名称 <b>*</b></span><input v-model.trim="promptSettings.templateName" placeholder="例如：未成年充值专项模板"><small>填写容易识别的业务名称，建议包含适用游戏或咨询场景。</small></label><label><span>用途说明</span><input v-model.trim="promptSettings.description" placeholder="例如：用于退款及未成年充值问题整理"><small>说明适用范围和与其他模板的差异，便于后续选择。</small></label><div><span>模板状态</span><strong>{{ promptSettings.active ? '当前问题整理正在使用' : promptSettings.version || '尚未保存' }}</strong></div></section>
            <section class="prompt-form-grid">
              <label class="panel prompt-editor"><span>01 · 核心问题提取 <b>*</b></span><small>说明模型角色、只提取一个核心问题，并禁止输出解释或虚构信息。</small><textarea v-model="promptSettings.coreQuestionPrompt" rows="9" placeholder="示例：你是客服问题提取器，请从会话中提取一个核心问题，只输出问题文本……"></textarea></label>
              <label class="panel prompt-editor prompt-editor-large"><span>02 · 标准问答与分类生成 <b>*</b></span><small>必须要求返回 standardQuestion、standardAnswer、categoryLevels 三个字段，并说明答案证据不足时的处理方式。</small><textarea v-model="promptSettings.standardQaPrompt" rows="22" placeholder="请定义严格 JSON 输出格式、标准问题规则、答案证据约束及分类层级要求……"></textarea></label>
              <label class="panel prompt-editor"><span>03 · 格式错误重试 <b>*</b></span><small>用于首次结果无法解析时纠正格式，应保留字段名、合法 JSON 和禁止额外文字等约束。</small><textarea v-model="promptSettings.retryPrompt" rows="9" placeholder="示例：上一次输出格式错误，请只返回包含指定字段的合法 JSON 对象……"></textarea></label>
            </section>
          </section>
        </div>
      </template>

      <div v-if="selectedSession" class="drawer-mask" @click.self="selectedSession = null">
        <aside class="session-drawer">
          <header><div><small>会话 {{ selectedSession.session.sessionId }}</small><h2>{{ selectedSession.session.customerName || '匿名客户' }}</h2></div><button @click="selectedSession = null">×</button></header>
          <section class="drawer-meta"><div><span>子会话 ID</span><b>{{ selectedSession.session.subSessionId }}</b></div><div><span>客服</span><b>{{ selectedSession.session.agentNickName || '-' }}</b></div><div><span>消息数量</span><b>{{ selectedSession.session.messageCount }}</b></div><div><span>状态</span><b>{{ selectedSession.session.status === 'CLOSED' ? '已关闭' : '进行中' }}</b></div></section>
          <section class="review-form"><h3>会话处理信息</h3><label><span>处理状态标题</span><input v-model="sessionEdit.resolvedStateTitle" placeholder="例如：已解决"></label><label><span>处理状态名称</span><input v-model="sessionEdit.resolvedStateName" placeholder="状态标识"></label><label><span>处理结果</span><textarea v-model="sessionEdit.resolvedStateValue" rows="3" placeholder="补充处理结果"></textarea></label><div><button class="save-button" :disabled="loading" @click="saveSession">保存修改</button></div></section>
          <section class="message-list"><h3>会话消息</h3><article v-for="message in selectedSession.messages" :key="message.id" :class="['message-item', message.sender]"><div><b>{{ message.sender === 'agent' ? '客服' : message.sender === 'customer' ? '客户' : '系统' }}</b><time>{{ formatTime(message.createdAt) }}</time></div><p>{{ message.content || `[${message.messageType || '事件'}]` }}</p></article><div v-if="!selectedSession.messages.length" class="empty-state">尚未同步会话详情</div></section>
        </aside>
      </div>
    </main>
  </div>
</template>
