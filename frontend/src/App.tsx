import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { api, ApiError, LOGIN_URL, logout, type Me } from './api'
import DashboardView from './views/DashboardView'
import MessagesView from './views/MessagesView'
import MyWorkView from './views/MyWorkView'
import ProjectsView from './views/ProjectsView'
import AdminView from './views/AdminView'
import TeamsView from './views/TeamsView'
import './App.css'

type Tab = 'dashboard' | 'work' | 'messages' | 'projects' | 'teams' | 'admin'

export default function App() {
  const [tab, setTab] = useState<Tab>('dashboard')
  const me = useQuery({
    queryKey: ['me'],
    queryFn: () => api.get<Me>('/api/me'),
    retry: false,
  })
  const unread = useQuery({
    queryKey: ['unread'],
    queryFn: () => api.get<{ unread: number }>('/api/messages/unread-count'),
    enabled: !!me.data,
    refetchInterval: 15000,
  })

  if (me.isLoading) return <p className="page">Loading…</p>

  if (me.error instanceof ApiError && me.error.status === 401) {
    return (
      <main className="login">
        <img src="/logo.png" alt="Team Management" width={120} />
        <h1>Team Management</h1>
        <p>Sign in with GitHub to see your projects, tasks and teammates.</p>
        <a className="button" href={LOGIN_URL}>Sign in with GitHub</a>
      </main>
    )
  }
  if (!me.data) return <p className="page">Failed to load: {String(me.error)}</p>

  const user = me.data
  const canManage = user.role === 'ADMIN' || user.role === 'TEAM_LEAD'
  const tabs: [Tab, string][] = [
    ['dashboard', 'Dashboard'],
    ['work', 'My work'],
    ['messages', unread.data?.unread ? `Messages (${unread.data.unread})` : 'Messages'],
    ['projects', 'Projects'],
    ['teams', 'Teams'],
  ]
  if (user.role === 'ADMIN') tabs.push(['admin', 'Users'])

  return (
    <>
      <header className="topbar">
        <img src="/logo.png" alt="" height={32} />
        <strong>Team Management</strong>
        <nav>
          {tabs.map(([key, label]) => (
            <button key={key} className={tab === key ? 'active' : ''} onClick={() => setTab(key)}>
              {label}
            </button>
          ))}
        </nav>
        <span className="who">
          {user.avatarUrl && <img src={user.avatarUrl} alt="" height={24} />}
          {user.login} <em>({user.role})</em>
          <button onClick={logout}>Log out</button>
        </span>
      </header>
      <main className="page">
        {tab === 'dashboard' && <DashboardView />}
        {tab === 'work' && <MyWorkView me={user} />}
        {tab === 'messages' && <MessagesView me={user} />}
        {tab === 'projects' && <ProjectsView canManage={canManage} />}
        {tab === 'teams' && <TeamsView canManage={canManage} />}
        {tab === 'admin' && <AdminView me={user} />}
      </main>
    </>
  )
}
