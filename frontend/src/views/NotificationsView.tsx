import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { api, type Message } from '../api'

export default function NotificationsView({ navigate }: { navigate: (tab: 'messages' | 'work') => void }) {
  const [filter, setFilter] = useState<'unread' | 'all'>('unread')
  const qc = useQueryClient()
  const inbox = useQuery({ queryKey: ['inbox'], queryFn: () => api.get<Message[]>('/api/messages/inbox'), refetchInterval: 15000 })
  const markRead = useMutation({
    mutationFn: (id: number) => api.post(`/api/messages/${id}/read`),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['inbox'] })
      qc.invalidateQueries({ queryKey: ['unread'] })
    },
  })
  const entries = (inbox.data ?? []).filter((item) => filter === 'all' || !item.readAt)
  const unread = inbox.data?.filter((item) => !item.readAt).length ?? 0

  return (
    <section className="notification-center">
      <div className="notification-heading">
        <div><h2>Notification inbox</h2><p>{unread} unread · Messages and task updates stay here across visits.</p></div>
        <div className="task-view-switch" aria-label="Notification filter">
          <button type="button" aria-pressed={filter === 'unread'} onClick={() => setFilter('unread')}>Unread</button>
          <button type="button" aria-pressed={filter === 'all'} onClick={() => setFilter('all')}>All</button>
        </div>
      </div>
      {inbox.isLoading && <p>Loading notifications...</p>}
      {inbox.error && <p className="bad" role="alert">Could not load notifications: {inbox.error.message}</p>}
      {markRead.error && <p className="bad" role="alert">Could not mark notification read: {markRead.error.message}</p>}
      {inbox.data && entries.length === 0 && <p className="notification-empty">{filter === 'unread' ? 'You are all caught up.' : 'No notifications yet.'}</p>}
      <div className="notification-list">
        {entries.map((item) => {
          const taskNotice = item.senderLogin === 'system'
          return (
            <article key={item.id} className={`notification-item ${item.readAt ? '' : 'notification-unread'}`}>
              <span className={`notification-icon ${taskNotice ? 'notification-icon-task' : ''}`} aria-hidden="true">{taskNotice ? '✓' : '✉'}</span>
              <div className="notification-content">
                <div className="notification-meta"><strong>{taskNotice ? 'Task update' : `Message from ${item.senderLogin}`}</strong>
                  <time dateTime={item.createdAt}>{new Date(item.createdAt).toLocaleString()}</time></div>
                <p>{item.body}</p>
                <div className="notification-actions">
                  <button type="button" onClick={() => navigate(taskNotice ? 'work' : 'messages')}>{taskNotice ? 'Open my work' : 'Open messages'}</button>
                  {!item.readAt && <button type="button" disabled={markRead.isPending} onClick={() => markRead.mutate(item.id)}>Mark read / dismiss</button>}
                  {item.readAt && <span>Read</span>}
                </div>
              </div>
            </article>
          )
        })}
      </div>
    </section>
  )
}
