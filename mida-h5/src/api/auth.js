import { get, post, put } from './request'

export function sendSmsCode(phone) {
  return post('/auth/sms-codes', { phone }, { idempotent: false })
}

export function sendEmailCode(email) {
  return post('/auth/email-codes', { email }, { idempotent: false })
}

export function loginByEmail(payload) {
  return post('/auth/email-sessions', payload)
}

export function bindEmailAndLogin(payload) {
  return post('/auth/email-bind-sessions', payload, {
    idempotent: true,
    idempotencySignature: `email-bind ${payload.email} ${payload.phone}`
  })
}

export function register(payload) {
  return post('/auth/registrations', payload, {
    idempotent: true,
    idempotencySignature: `register ${payload.phone}`
  })
}

export function login(payload) {
  return post('/auth/sessions', payload)
}

export function submitVerification(payload) {
  return post('/auth/verifications', payload, {
    idempotent: true,
    idempotencySignature: `verification ${payload.authType} ${payload.materialDigest}`
  })
}

export function getVerification(recordId) {
  return get(`/auth/verifications/${recordId}`)
}

export function getProfile() {
  return get('/users/profile')
}

export function updateProfile(payload) {
  return put('/users/profile', payload, {
    idempotent: true,
    idempotencySignature: `profile ${JSON.stringify(payload)}`
  })
}

export function getUserCard(userId) {
  return get(`/users/${userId}/card`)
}

export function getUserHomepage(userId) {
  return get(`/users/${userId}/homepage`)
}
