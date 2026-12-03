import type { Message } from './api'

export function newDirectMessageCount(messages: Message[], previous: Set<number> | null): number {
  return messages.filter((message) => message.senderLogin !== 'system' && !message.readAt && (!previous || !previous.has(message.id))).length
}

export function newTaskNotificationCount(messages: Message[], previous: Set<number> | null): number {
  return messages.filter((message) => message.senderLogin === 'system' && !message.readAt && (!previous || !previous.has(message.id))).length
}
