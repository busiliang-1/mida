const ACCESS_KEY = 'mida_access_token'
const REFRESH_KEY = 'mida_refresh_token'
const USER_KEY = 'mida_user_id'

export function getAccessToken() {
  return localStorage.getItem(ACCESS_KEY) || ''
}

export function getRefreshToken() {
  return localStorage.getItem(REFRESH_KEY) || ''
}

export function getUserId() {
  return localStorage.getItem(USER_KEY) || ''
}

export function setTokens({ accessToken, refreshToken, userId }) {
  if (accessToken) localStorage.setItem(ACCESS_KEY, accessToken)
  if (refreshToken) localStorage.setItem(REFRESH_KEY, refreshToken)
  if (userId) localStorage.setItem(USER_KEY, String(userId))
}

export function clearTokens() {
  localStorage.removeItem(ACCESS_KEY)
  localStorage.removeItem(REFRESH_KEY)
  localStorage.removeItem(USER_KEY)
}

export function hasToken() {
  return Boolean(getAccessToken())
}
