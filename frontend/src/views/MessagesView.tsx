import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { api, type Me, type Message, type MessageContact, type Project } from '../api'

export default function MessagesView({ me }: { me: Me }) {
  const qc = useQueryClient()
  const [target, setTarget] = useState('')
  const [body, setBody] = useState('')

  const projects = useQuery({ queryKey: ['projects'], queryFn: () => api.get<Project[]>('/api/projects') })
  const contacts = useQuery({ queryKey: ['message-contacts'], queryFn: () => api.get<MessageContact[]>('/api/messages/contacts') })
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
            {m.senderLogin !== 'system' && <> <button disabled={send.isPending} onClick={() => setTarget(m.senderLogin)}>Reply</button></>}
          </div>
        ))}
        {inbox.data && !inbox.data.length && <span className="no">No messages.</span>}
      </div>

      <h2>Conversation</h2>
      {projects.error && <p className="bad">Could not load project channels: {projects.error.message}</p>}
      {contacts.error && <p className="bad">Could not load team members: {contacts.error.message}</p>}
      <div className="row">
        <select aria-label="Select a team or project member" value={contacts.data?.some((contact) => contact.registered && contact.login === person) ? person : ''}
          disabled={send.isPending || contacts.isLoading} onChange={(e) => setTarget(e.target.value)}>
          <option value="">Select a team or project member…</option>
          {contacts.data?.map((contact) => (
            <option key={contact.login} value={contact.login} disabled={!contact.registered}>
              {contact.name ? `${contact.name} (${contact.login})` : contact.login}{!contact.registered ? ' — not signed in yet' : ''}
            </option>
          ))}
        </select>
        <input
          className="grow"
          aria-label="GitHub login"
          placeholder="or enter a GitHub login…"
          value={isChannel ? '' : target}
          disabled={send.isPending}
          onChange={(e) => setTarget(e.target.value)}
        />
        <select value={isChannel ? target : ''} disabled={send.isPending} onChange={(e) => setTarget(e.target.value)}>
          <option value="">or project channel…</option>
          {projects.data?.map((p) => <option key={p.id} value={`project:${p.id}`}>{p.name ?? `#${p.id}`}</option>)}
        </select>
      </div>
      <p className="no">Direct messages require a shared team or project, and the recipient must sign in first.</p>
      {thread.error && <p className="bad">{String(thread.error)}</p>}
      <div className="chat">
        {!target && <span className="no">Choose a recipient or project channel to start a conversation.</span>}
        {target && thread.isLoading && <span className="no">Loading conversation...</span>}
        {thread.data?.map((m) => (
          <div key={m.id} className="msg">
            <b>{m.senderLogin === me.login ? 'You' : m.senderLogin}</b>: {m.body}<small>{time(m)}</small>
          </div>
        ))}
        {target && thread.data && thread.data.length === 0 && <span className="no">No messages in this conversation yet.</span>}
      </div>
      <form
        className="row"
        onSubmit={(e) => {
          e.preventDefault()
          if (body.trim() && target && !send.isPending) send.mutate()
        }}
      >
        <input className="grow" placeholder="Write a message…" value={body} maxLength={4000} disabled={send.isPending}
          onChange={(e) => setBody(e.target.value)} />
        <button disabled={!body.trim() || !target || send.isPending}>{send.isPending ? 'Sending...' : 'Send'}</button>
      </form>
      {send.error && <p className="bad" role="alert">Could not send message: {send.error.message}</p>}
    </>
  )
}
