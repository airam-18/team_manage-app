import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { api, type Me, type Message, type Project } from '../api'

export default function MessagesView({ me }: { me: Me }) {
  const qc = useQueryClient()
  const [target, setTarget] = useState('')
  const [body, setBody] = useState('')

  const projects = useQuery({ queryKey: ['projects'], queryFn: () => api.get<Project[]>('/api/projects') })
  const isChannel = target.startsWith('project:')
  const channelId = isChannel ? Number(target.slice(8)) : null
  const person = !isChannel ? target.trim() : ''

  const inbox = useQuery({
    queryKey: ['inbox'],
    queryFn: () => api.get<Message[]>('/api/messages/inbox'),
    refetchInterval: 15000,
  })
  const thread = useQuery({
    queryKey: ['thread', target],
    queryFn: () =>
      isChannel
        ? api.get<Message[]>(`/api/projects/${channelId}/messages`)
        : api.get<Message[]>(`/api/messages/with/${encodeURIComponent(person)}`),
    enabled: isChannel || person.length > 0,
    refetchInterval: 10000,
  })

  const send = useMutation({
    mutationFn: () =>
      api.post('/api/messages', isChannel ? { projectId: channelId, body } : { recipientLogin: person, body }),
    onSuccess: () => {
      setBody('')
      qc.invalidateQueries({ queryKey: ['thread', target] })
    },
    onError: (e: Error) => alert(e.message),
  })
  const markRead = useMutation({
    mutationFn: (id: number) => api.post(`/api/messages/${id}/read`),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['inbox'] })
      qc.invalidateQueries({ queryKey: ['unread'] })
    },
    onError: (e: Error) => alert(e.message),
  })

  const time = (m: Message) => new Date(m.createdAt).toLocaleString()

  return (
    <>
      <h2>Inbox</h2>
      {inbox.error && <p className="bad">Could not load inbox: {inbox.error.message}</p>}
      <div className="chat">
        {inbox.data?.map((m) => (
          <div key={m.id} className={`msg ${m.readAt ? '' : 'unread'}`}>
            <b>{m.senderLogin}</b>: {m.body}<small>{time(m)}</small>
            {!m.readAt && <> <button onClick={() => markRead.mutate(m.id)}>Mark read</button></>}
            {m.senderLogin !== 'system' && <> <button onClick={() => setTarget(m.senderLogin)}>Reply</button></>}
          </div>
        ))}
        {inbox.data && !inbox.data.length && <span className="no">No messages.</span>}
      </div>

      <h2>Conversation</h2>
      {projects.error && <p className="bad">Could not load project channels: {projects.error.message}</p>}
      <div className="row">
        <input
          className="grow"
          placeholder="GitHub login…"
          value={isChannel ? '' : target}
          onChange={(e) => setTarget(e.target.value)}
        />
        <select value={isChannel ? target : ''} onChange={(e) => setTarget(e.target.value)}>
          <option value="">or project channel…</option>
          {projects.data?.map((p) => <option key={p.id} value={`project:${p.id}`}>{p.name ?? `#${p.id}`}</option>)}
        </select>
      </div>
      {thread.error && <p className="bad">{String(thread.error)}</p>}
      <div className="chat">
        {thread.data?.map((m) => (
          <div key={m.id} className="msg">
            <b>{m.senderLogin === me.login ? 'You' : m.senderLogin}</b>: {m.body}<small>{time(m)}</small>
          </div>
        ))}
      </div>
      <form
        className="row"
        onSubmit={(e) => {
          e.preventDefault()
          if (body.trim() && target) send.mutate()
        }}
      >
        <input className="grow" placeholder="Write a message…" value={body} maxLength={4000}
          onChange={(e) => setBody(e.target.value)} />
        <button disabled={!body.trim() || !target || send.isPending}>Send</button>
      </form>
    </>
  )
}
