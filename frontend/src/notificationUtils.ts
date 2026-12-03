import type { Message, TaskItem } from './api'
import { deadlineState } from './taskUtils.ts'

export function newDirectMessageCount(messages: Message[], previous: Set<number> | null): number {
  if (!previous) return 0
  return messages.filter((message) => !message.readAt && !previous.has(message.id)).length
}

export function taskNotificationCounts(tasks: TaskItem[], previous: Map<number, string> | null, now: Date) {
  let newAssignments = 0
  let due = 0
  const current = new Map<number, string>()
  for (const task of tasks) {
    const state = deadlineState(task, now)
    current.set(task.id, state)
    if (previous && !previous.has(task.id)) newAssignments++
    if ((state === 'overdue' || state === 'soon') && (!previous || previous.get(task.id) !== state)) due++
  }
  return { current, newAssignments, due }
}
