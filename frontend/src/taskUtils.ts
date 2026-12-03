import type { TaskItem } from './api'

export const statuses = [
  ['TODO', 'To do'],
  ['IN_PROGRESS', 'In progress'],
  ['IN_REVIEW', 'In review'],
  ['DONE', 'Done'],
] as const

export function localDate(date = new Date()): string {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

export function deadlineState(task: TaskItem, now = new Date()): 'overdue' | 'soon' | 'later' | 'none' {
  if (!task.deadline) return 'none'
  if (task.status === 'DONE') return 'later'
  const today = localDate(now)
  const end = new Date(now.getFullYear(), now.getMonth(), now.getDate() + 7)
  if (task.deadline < today) return 'overdue'
  if (task.deadline <= localDate(end)) return 'soon'
  return 'later'
}

export function formatDeadline(date: string | null): string {
  if (!date) return 'No deadline'
  const [year, month, day] = date.split('-').map(Number)
  return new Intl.DateTimeFormat(undefined, { month: 'short', day: 'numeric', year: 'numeric' })
    .format(new Date(year, month - 1, day))
}

export function taskKind(kind: string | null): string {
  return kind === 'TASK' ? 'Task' : kind === 'PULL_REQUEST' ? 'Pull request' : kind === 'ISSUE' ? 'Issue' : kind ?? 'Unknown'
}

export function statusLabel(status: string | null): string {
  return statuses.find(([value]) => value === status)?.[1] ?? status ?? 'Unknown'
}

export function sortTasks(tasks: TaskItem[]): TaskItem[] {
  return [...tasks].sort((a, b) => {
    const done = Number(a.status === 'DONE') - Number(b.status === 'DONE')
    if (done) return done
    if (a.deadline && b.deadline) return a.deadline.localeCompare(b.deadline) || a.id - b.id
    if (a.deadline) return -1
    if (b.deadline) return 1
    return a.id - b.id
  })
}
