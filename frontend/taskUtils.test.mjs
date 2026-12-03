import { test } from 'node:test'
import assert from 'node:assert/strict'
import { boardGroups, calendarDays, deadlineState, localDate, sortTasks, taskPriority } from './src/taskUtils.ts'
import { newDirectMessageCount, newTaskNotificationCount } from './src/notificationUtils.ts'

const task = (id, deadline, status = 'TODO') => ({ id, deadline, status })
const now = new Date(2026, 11, 3, 23, 45)

test('deadline groups use local calendar days and exclude completed items', () => {
  assert.equal(localDate(now), '2026-12-03')
  assert.equal(deadlineState(task(1, '2026-12-02'), now), 'overdue')
  assert.equal(deadlineState(task(1, '2026-12-03'), now), 'soon')
  assert.equal(deadlineState(task(1, '2026-12-10'), now), 'soon')
  assert.equal(deadlineState(task(1, '2026-12-11'), now), 'later')
  assert.equal(deadlineState(task(1, '2026-12-02', 'DONE'), now), 'later')
  assert.equal(deadlineState(task(1, null), now), 'none')
})

test('sorts open work by deadline with completed and undated tasks last', () => {
  const tasks = [task(1, '2026-12-01', 'DONE'), task(2, null), task(3, '2026-12-09'), task(4, '2026-12-03')]
  assert.deepEqual(sortTasks(tasks).map((item) => item.id), [4, 3, 2, 1])
  assert.deepEqual(tasks.map((item) => item.id), [1, 2, 3, 4])
})

test('board retains unknown statuses and distinguishes imported priority', () => {
  const tasks = [
    { ...task(1, null), kind: 'TASK', priority: null },
    { ...task(2, null, 'IN_REVIEW'), kind: 'ISSUE', priority: null },
    { ...task(3, null, 'OTHER_STATUS'), kind: 'TASK', priority: 'HIGH' },
  ]
  const groups = boardGroups(tasks)
  assert.deepEqual(groups.map((group) => group.tasks.map((item) => item.id)), [[1], [], [2], [], [3]])
  assert.equal(taskPriority(tasks[0]), 'MEDIUM')
  assert.equal(taskPriority(tasks[1]), null)
  assert.equal(taskPriority(tasks[2]), 'HIGH')
})

test('calendar uses Monday-first local dates across leap years and year boundaries', () => {
  const february = calendarDays(new Date(2024, 1, 15))
  assert.equal(february.length, 42)
  assert.equal(localDate(february[0]), '2024-01-29')
  assert.equal(localDate(february[31]), '2024-02-29')
  assert.equal(localDate(february[41]), '2024-03-10')
  const january = calendarDays(new Date(2023, 0, 1))
  assert.equal(localDate(january[0]), '2022-12-26')
  assert.equal(localDate(january[6]), '2023-01-01')
  assert.equal(new Set(january.map(localDate)).size, 42)
})

test('alerts about unread direct messages on initial load and new arrivals', () => {
  const inbox = [{ id: 1, readAt: null }, { id: 2, readAt: null }, { id: 3, readAt: '2026-12-03' },
    { id: 4, senderLogin: 'system', readAt: null }]
  assert.equal(newDirectMessageCount(inbox, null), 2)
  assert.equal(newDirectMessageCount(inbox, new Set([1])), 1)
  assert.equal(newDirectMessageCount(inbox, new Set([1, 2, 3])), 0)
  assert.equal(newTaskNotificationCount(inbox, null), 1)
  assert.equal(newTaskNotificationCount(inbox, new Set([4])), 0)
})
