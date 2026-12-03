import { test } from 'node:test'
import assert from 'node:assert/strict'
import { deadlineState, localDate, sortTasks } from './src/taskUtils.ts'
import { newDirectMessageCount, taskNotificationCounts } from './src/notificationUtils.ts'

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

test('alerts about unread direct messages on initial load and new arrivals', () => {
  const inbox = [{ id: 1, readAt: null }, { id: 2, readAt: null }, { id: 3, readAt: '2026-12-03' }]
  assert.equal(newDirectMessageCount(inbox, null), 2)
  assert.equal(newDirectMessageCount(inbox, new Set([1])), 1)
  assert.equal(newDirectMessageCount(inbox, new Set([1, 2, 3])), 0)
})

test('alerts about new assignments and deadline state changes without repeated notices', () => {
  const tasks = [task(1, '2026-12-04'), task(2, '2026-12-02'), task(3, null)]
  const first = taskNotificationCounts(tasks, null, now)
  assert.equal(first.newAssignments, 0)
  assert.equal(first.due, 2)
  assert.deepEqual(taskNotificationCounts(tasks, first.current, now), { current: first.current, newAssignments: 0, due: 0 })
  const changed = taskNotificationCounts([task(1, '2026-12-02'), task(4, '2026-12-05')], first.current, now)
  assert.equal(changed.newAssignments, 1)
  assert.equal(changed.due, 2)
})
