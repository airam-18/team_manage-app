import { useQuery } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { api, type Message, type MyTasks } from './api'
import { newDirectMessageCount, taskNotificationCounts } from './notificationUtils'

type Notice = { id: number; text: string; destination: 'messages' | 'work' }

export default function WorkspaceNotifications({ navigate }: { navigate: (tab: 'messages' | 'work') => void }) {
  const [notices, setNotices] = useState<Notice[]>([])
  const nextId = useRef(0)
  const previousMessages = useRef<Set<number> | null>(null)
  const previousTasks = useRef<Map<number, string> | null>(null)
  const inbox = useQuery({ queryKey: ['inbox'], queryFn: () => api.get<Message[]>('/api/messages/inbox'), refetchInterval: 15000 })
  const work = useQuery({ queryKey: ['my-tasks'], queryFn: () => api.get<MyTasks>('/api/me/tasks'), refetchInterval: 30000 })

  useEffect(() => {
    if (!inbox.data) return
    const current = new Set(inbox.data.map((message) => message.id))
    if (previousMessages.current) {
      const count = newDirectMessageCount(inbox.data, previousMessages.current)
      if (count) {
        const id = ++nextId.current
        setNotices((items) => [...items, { id, text: `${count} new direct ${count === 1 ? 'message' : 'messages'}.`, destination: 'messages' }])
      }
    }
    previousMessages.current = current
  }, [inbox.data, inbox.dataUpdatedAt])

  useEffect(() => {
    if (!work.data) return
    const { current, newAssignments, due } = taskNotificationCounts(work.data.assigned, previousTasks.current, new Date())
    if (newAssignments || due) {
      const parts: string[] = []
      if (newAssignments) parts.push(`${newAssignments} new ${newAssignments === 1 ? 'assignment' : 'assignments'}`)
      if (due) parts.push(`${due} ${due === 1 ? 'task is' : 'tasks are'} due soon or overdue`)
      const id = ++nextId.current
      setNotices((items) => [...items, { id, text: `${parts.join('; ')}.`, destination: 'work' }])
    }
    previousTasks.current = current
  }, [work.data, work.dataUpdatedAt])

  return (
    <aside className="notice-stack" aria-label="Workspace notifications" aria-live="polite">
      {notices.map((notice) => (
        <div className="notice" key={notice.id}>
          <div><strong>{notice.destination === 'messages' ? 'New message' : 'Your tasks'}</strong><p>{notice.text}</p>
            <button className="notice-link" onClick={() => { navigate(notice.destination); setNotices((items) => items.filter((item) => item.id !== notice.id)) }}>
              {notice.destination === 'messages' ? 'Open messages' : 'Open my work'}
            </button></div>
          <button className="notice-dismiss" aria-label="Dismiss notification" onClick={() => setNotices((items) => items.filter((item) => item.id !== notice.id))}>×</button>
        </div>
      ))}
      {(inbox.error || work.error) && <div className="notice notice-error" role="status">Notifications could not be refreshed. Check your connection.</div>}
    </aside>
  )
}
