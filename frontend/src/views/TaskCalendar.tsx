import { useState } from 'react'
import { safeUrl, type TaskItem } from '../api'
import { calendarDays, deadlineState, localDate, priorityLabel, statusLabel, taskKind, taskPriority } from '../taskUtils'

export default function TaskCalendar({ tasks, now, onEdit, editDisabled }: {
  tasks: TaskItem[]
  now: Date
  onEdit: (task: TaskItem) => void
  editDisabled: boolean
}) {
  const [month, setMonth] = useState(() => new Date(now.getFullYear(), now.getMonth(), 1, 12))
  const days = calendarDays(month)
  const today = localDate(now)
  const monthLabel = new Intl.DateTimeFormat(undefined, { month: 'long', year: 'numeric' }).format(month)
  const fullDate = new Intl.DateTimeFormat(undefined, { weekday: 'long', month: 'long', day: 'numeric', year: 'numeric' })
  const byDay = new Map<string, TaskItem[]>()
  for (const task of tasks) {
    if (task.deadline) {
      const dayTasks = byDay.get(task.deadline) ?? []
      dayTasks.push(task)
      byDay.set(task.deadline, dayTasks)
    }
  }
  const monthCount = days.filter((day) => day.getMonth() === month.getMonth())
    .reduce((count, day) => count + (byDay.get(localDate(day))?.length ?? 0), 0)
  const undatedCount = tasks.filter((task) => !task.deadline).length
  const changeMonth = (offset: number) => setMonth(new Date(month.getFullYear(), month.getMonth() + offset, 1, 12))

  return (
    <section className="task-calendar" aria-label="Task deadline calendar">
      <div className="task-calendar-toolbar">
        <div><h3 aria-live="polite">{monthLabel}</h3>
          <p>{monthCount} {monthCount === 1 ? 'task' : 'tasks'} with deadlines this month
            {undatedCount > 0 && ` · ${undatedCount} without a deadline not shown`}</p>
        </div>
        <div className="task-calendar-controls">
          <button type="button" aria-label="Previous month" onClick={() => changeMonth(-1)}>‹</button>
          <button type="button" onClick={() => setMonth(new Date(now.getFullYear(), now.getMonth(), 1, 12))}>Today</button>
          <button type="button" aria-label="Next month" onClick={() => changeMonth(1)}>›</button>
        </div>
      </div>
      <div className="task-calendar-scroll">
        <table className="task-calendar-table" aria-label={`Deadlines for ${monthLabel}`}>
          <thead><tr>{['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'].map((day) => (
            <th key={day} scope="col">{day}</th>
          ))}</tr></thead>
          <tbody>{Array.from({ length: 6 }, (_, week) => (
            <tr key={week}>{days.slice(week * 7, week * 7 + 7).map((day) => {
              const date = localDate(day)
              const currentMonth = day.getMonth() === month.getMonth()
              const dayTasks = currentMonth ? byDay.get(date) ?? [] : []
              return (
                <td key={date} className={currentMonth ? '' : 'task-calendar-outside'}>
                  <time dateTime={date} aria-label={fullDate.format(day)} className={date === today ? 'task-calendar-today' : ''}>{day.getDate()}</time>
                  {dayTasks.map((task) => {
                    const href = safeUrl(task.githubUrl)
                    return (
                      <div key={task.id} className={`task-calendar-item task-calendar-item-${deadlineState(task, now)}`}>
                        {task.kind === 'TASK' ? (
                          <button type="button" disabled={editDisabled} onClick={() => onEdit(task)}
                            aria-label={`Edit ${task.title ?? 'task'}`}>{task.title ?? 'Untitled task'}</button>
                        ) : href ? (
                          <a href={href} target="_blank" rel="noreferrer">{task.title ?? 'Untitled item'}</a>
                        ) : <strong>{task.title ?? 'Untitled item'}</strong>}
                        <small>{taskKind(task.kind)} · {statusLabel(task.status)}</small>
                        <small>{task.assigneeLogin ?? 'Unassigned'} · {priorityLabel(taskPriority(task))}</small>
                        {deadlineState(task, now) === 'overdue' && <small className="task-calendar-warning">Overdue</small>}
                      </div>
                    )
                  })}
                </td>
              )
            })}</tr>
          ))}</tbody>
        </table>
      </div>
      <p className="task-calendar-hint">Only tasks with deadlines appear on the calendar. Select a manual task to edit it.</p>
    </section>
  )
}
