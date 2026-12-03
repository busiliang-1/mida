import { adminHttp, v1Http } from './http'

/**
 * 路径约定（以当前后端 OpenAPI 为准，2026-12）：
 * - 审核/风控：/api/v1/admin/**        （v1Http）
 * - 需求审核：/admin-api/mate/demand/**（adminHttp）
 * - 系统配置：/admin-api/infra/**
 * 列表接口后端只提供游标分页，参数是 cursor / size，返回 { list, nextCursor, hasMore }。
 */

export function login({ username, password }) {
  return adminHttp.post('/system/auth/login', { username, password })
}

export function getPermissionInfo() {
  return adminHttp.get('/system/auth/get-permission-info')
}

// ========== 认证审核 ==========
export function pageAuthRecords(params) {
  return v1Http.get('/admin/auth-records/page', { params })
}

export function reviewAuthRecord(data) {
  return v1Http.put('/admin/auth-records/review', data)
}

// ========== 平台用户 ==========
export function pageUsers(params) {
  return v1Http.get('/admin/users/page', { params })
}

// ========== 举报与风控 ==========
export function pageReports(params) {
  return v1Http.get('/admin/risk/report/page', { params })
}

export function reviewReport(data) {
  return v1Http.put('/admin/risk/report/review', data)
}

export function addBlacklist(data) {
  return v1Http.post('/admin/risk/blacklist/add', data)
}

export function removeBlacklist(userId) {
  return v1Http.delete('/admin/risk/blacklist/remove', { params: { userId } })
}

export function listRiskEvents(userId) {
  return v1Http.get('/admin/risk/event/list', { params: { userId } })
}

export function scoreRisk(data) {
  return v1Http.post('/admin/risk/score', data)
}

export function getSensitiveDictVersion() {
  return v1Http.get('/admin/risk/audit/dict-version')
}

export function checkSensitiveText(text) {
  return v1Http.post('/admin/risk/audit/check', { text })
}

export function addSensitiveWord(word) {
  return v1Http.post('/admin/risk/audit/reload', { word })
}

// ========== 需求审核 ==========
export function pageDemands(params) {
  return adminHttp.get('/mate/demand/page', { params })
}

export function reviewDemand(data) {
  return adminHttp.put('/mate/demand/review', data)
}

// ========== 内容管理（运营兜底增删改） ==========
export function updateDemandByAdmin(id, data) {
  return v1Http.put(`/admin/demands/${id}`, data)
}

export function deleteDemandByAdmin(id) {
  return v1Http.delete(`/admin/demands/${id}`)
}

export function updateMomentByAdmin(id, data) {
  return v1Http.put(`/admin/moments/${id}`, data)
}

export function deleteMomentByAdmin(id) {
  return v1Http.delete(`/admin/moments/${id}`)
}

export function updateGoodsByAdmin(id, data) {
  return v1Http.put(`/admin/goods/${id}`, data)
}

export function deleteGoodsByAdmin(id) {
  return v1Http.delete(`/admin/goods/${id}`)
}

export function pageGoodsByAdmin(params) {
  return v1Http.get('/admin/goods/page', { params })
}

// ========== 平台用户编辑 / 删除 ==========
export function updateUserByAdmin(id, data) {
  return v1Http.put(`/admin/users/${id}`, data)
}

export function deleteUserByAdmin(id) {
  return v1Http.delete(`/admin/users/${id}`)
}

// ========== 管理员个人资料（走芋道原生 profile 接口） ==========
export function getAdminProfile() {
  return adminHttp.get('/system/user/profile/get')
}

export function updateAdminProfile(data) {
  return adminHttp.put('/system/user/profile/update', data)
}

export function updateAdminPassword(data) {
  return adminHttp.put('/system/user/profile/update-password', data)
}

// ========== 运维配置 ==========
export function pageConfigs(params) {
  return adminHttp.get('/infra/config/page', { params })
}

export function createConfig(data) {
  return adminHttp.post('/infra/config/create', data)
}

export function updateConfig(data) {
  return adminHttp.put('/infra/config/update', data)
}
