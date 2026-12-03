import { useQuery } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { api, type Message } from './api'
import { newDirectMessageCount, newTaskNotificationCount } from './notificationUtils'

type Notice = { id: number; text: string; destination: 'messages' | 'work' }

export default function WorkspaceNotifications({ navigate }: { navigate: (tab: 'messages' | 'work') => void }) {
  const [notices, setNotices] = useState<Notice[]>([])
  const nextId = useRef(0)
  const previousMessages = useRef<Set<number> | null>(null)
  const inbox = useQuery({ queryKey: ['inbox'], queryFn: () => api.get<Message[]>('/api/messages/inbox'), refetchInterval: 15000, refetchIntervalInBackground: true })

  useEffect(() => {
    if (!inbox.data) return
    const current = new Set(inbox.data.map((message) => message.id))
    const count = newDirectMessageCount(inbox.data, previousMessages.current)
    if (count) {
      const id = ++nextId.current
      setNotices((items) => [...items, { id, text: `${count} unread direct ${count === 1 ? 'message' : 'messages'}.`, destination: 'messages' }])
    }
    const taskCount = newTaskNotificationCount(inbox.data, previousMessages.current)
    if (taskCount) {
      const id = ++nextId.current
      setNotices((items) => [...items, { id, text: `${taskCount} unread task ${taskCount === 1 ? 'notification' : 'notifications'}.`, destination: 'work' }])
    }
    previousMessages.current = current
  }, [inbox.data, inbox.dataUpdatedAt])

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
      {inbox.error && <div className="notice notice-error" role="status">Notifications could not be refreshed. Check your connection.</div>}
    </aside>
  )
}
