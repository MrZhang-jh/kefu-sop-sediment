async function request(path, options) {
  const response = await fetch(path, options)
  if (!response.ok) {
    const body = await response.json().catch(() => null)
    throw new Error(body?.message || body?.error || `请求失败：${response.status}`)
  }
  return response.json()
}

export function getOverview() {
  return request('/api/v1/metrics/overview')
}

export function getCleaningOverview() {
  return request('/api/v1/metrics/cleaning')
}

export function getQuestionOverview() { return request('/api/v1/metrics/questions') }

export function getBatches(page = 0, size = 50) {
  return request(`/api/v1/batches?page=${page}&size=${size}`)
}

function post(path, body) {
  return request(path, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) })
}

export function syncSessions(payload) { return post('/api/v1/sync/udesk/sessions', payload) }
export function syncPendingSessions() { return request('/api/v1/sync/udesk/sessions/pending', { method: 'POST' }) }
export function syncTickets(payload) { return post('/api/v1/sync/udesk/tickets', payload) }

export function getSessions(page = 0, size = 20, filters = {}) {
  const params = new URLSearchParams({ page, size })
  Object.entries(filters).filter(([, value]) => value).forEach(([key, value]) => params.set(key, value))
  return request(`/api/v1/sessions?${params}`)
}
export function getSessionProjects() { return request('/api/v1/sessions/projects') }
export function getSessionDetail(id) { return request(`/api/v1/sessions/${id}`) }
export function updateSession(id, payload) {
  return request(`/api/v1/sessions/${id}`, { method: 'PATCH', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(payload) })
}

export function getTickets(page = 0, size = 20) { return request(`/api/v1/tickets?page=${page}&size=${size}`) }
export function getTicketDetail(id, page = 0, size = 20) { return request(`/api/v1/tickets/${id}?page=${page}&size=${size}`) }
export function reviewTicketLink(linkId, accepted) {
  return request(`/api/v1/tickets/links/${linkId}`, { method: 'PATCH', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ accepted }) })
}
export function getQuestions(page = 0, size = 20, gameProject = '') {
  const project = gameProject ? `&gameProject=${encodeURIComponent(gameProject)}` : ''
  return request(`/api/v1/questions?page=${page}&size=${size}${project}`)
}
export function getQuestionProjects() { return request('/api/v1/questions/projects') }
export function getQuestionDetail(id, page = 0, size = 20) { return request(`/api/v1/questions/${id}?page=${page}&size=${size}`) }
export function updateQuestion(id, payload) {
  return request(`/api/v1/questions/${id}`, { method: 'PATCH', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(payload) })
}
export function classifyQuestions(limit = 20, gameProject = '') { return post('/api/v1/questions/classify', { limit, gameProject }) }
export async function exportQuestionsMarkdown(gameProject = '') {
  const project = gameProject ? `?gameProject=${encodeURIComponent(gameProject)}` : ''
  const response = await fetch(`/api/v1/questions/export${project}`)
  if (!response.ok) throw new Error(`导出失败：${response.status}`)
  return response.blob()
}
export function getPromptTemplates() { return request('/api/v1/prompt-settings/templates') }
export function createPromptTemplate(payload) { return request('/api/v1/prompt-settings/templates', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(payload) }) }
export function updatePromptTemplate(id, payload) { return request(`/api/v1/prompt-settings/templates/${id}`, { method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(payload) }) }
export function activatePromptTemplate(id) { return request(`/api/v1/prompt-settings/templates/${id}/activate`, { method: 'POST' }) }
export function getFeishuBases() { return request('/api/v1/feishu-bases') }
export function getFeishuBaseDetail(id) { return request(`/api/v1/feishu-bases/${id}`) }
export function addFeishuBase(url) { return post('/api/v1/feishu-bases', { url }) }
export function syncFeishuBase(id) { return request(`/api/v1/feishu-bases/${id}/sync`, { method: 'POST' }) }
export function deleteFeishuBase(id) { return request(`/api/v1/feishu-bases/${id}`, { method: 'DELETE' }) }
