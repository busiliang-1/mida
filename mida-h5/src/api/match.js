import { get, post } from './request'

export function reportLocation({ longitude, latitude, cityCode }) {
  return post('/users/location', { longitude, latitude, cityCode })
}

export function nearbyUsers({ radius, gender, cursor, size = 10, cityCode, longitude, latitude } = {}) {
  return get('/nearby/users', { radius, gender, cursor, size, cityCode, longitude, latitude })
}

export function swipe({ targetId, action }) {
  return post('/matches/swipes', { targetId, action }, {
    idempotent: true,
    idempotencySignature: `swipe ${targetId} ${action}`
  })
}

export function myMatches({ cursor, size = 10 } = {}) {
  return get('/matches', { cursor, size })
}
