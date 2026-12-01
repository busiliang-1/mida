import { adminHttp } from './http'

export function login({ username, password }) {
  return adminHttp.post('/system/auth/login', { username, password })
}

export function getPermissionInfo() {
  return adminHttp.get('/system/auth/get-permission-info')
}

export function pageAuthRecords(params) {
  return adminHttp.get('/mate/auth-record/page', { params })
}

export function reviewAuthRecord(data) {
  return adminHttp.put('/mate/auth-record/review', data)
}

export function pageReports(params) {
  return adminHttp.get('/mate/risk/report/page', { params })
}

export function pageDemands(params) {
  return adminHttp.get('/mate/demand/page', { params })
}

export function reviewDemand(data) {
  return adminHttp.put('/mate/demand/review', data)
}

export function reviewReport(data) {
  return adminHttp.put('/mate/risk/report/review', data)
}

export function addBlacklist(data) {
  return adminHttp.post('/mate/risk/blacklist/add', data)
}

export function removeBlacklist(userId) {
  return adminHttp.delete('/mate/risk/blacklist/remove', { params: { userId } })
}

export function listRiskEvents(userId) {
  return adminHttp.get('/mate/risk/event/list', { params: { userId } })
}

export function scoreRisk(data) {
  return adminHttp.post('/mate/risk/score', data)
}

export function getSensitiveDictVersion() {
  return adminHttp.get('/mate/risk/audit/dict-version')
}

export function checkSensitiveText(text) {
  return adminHttp.post('/mate/risk/audit/check', { text })
}

export function addSensitiveWord(word) {
  return adminHttp.post('/mate/risk/audit/reload', { word })
}

export function pageConfigs(params) {
  return adminHttp.get('/infra/config/page', { params })
}

export function createConfig(data) {
  return adminHttp.post('/infra/config/create', data)
}

export function updateConfig(data) {
  return adminHttp.put('/infra/config/update', data)
}
