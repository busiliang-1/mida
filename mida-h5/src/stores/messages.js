import { defineStore } from 'pinia'
import { ref } from 'vue'

/** 全局未读消息数：侧栏、底部导航和实时提示共用 */
export const useMessageStore = defineStore('messages', () => {
  const unread = ref(0)
  // 最近一次收到别人消息的时间，消息页据此刷新，保证删掉的会话有新消息能回来
  const lastIncomingAt = ref(0)

  function setUnread(value) {
    unread.value = Math.max(0, Number(value) || 0)
  }

  function bump() {
    unread.value += 1
    lastIncomingAt.value = Date.now()
  }

  function reset() {
    unread.value = 0
  }

  return { unread, lastIncomingAt, setUnread, bump, reset }
})
