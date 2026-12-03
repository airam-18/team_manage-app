import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { api, ApiError, LOGIN_URL, logout, type Me, type Message } from './api'
import DashboardView from './views/DashboardView'
import MessagesView from './views/MessagesView'
import MyWorkView from './views/MyWorkView'
import ProjectsView from './views/ProjectsView'
import AdminView from './views/AdminView'
import TeamsView from './views/TeamsView'
import TasksView from './views/TasksView'
import WorkspaceNotifications from './WorkspaceNotifications'
import NotificationsView from './views/NotificationsView'
import './App.css'

type Tab = 'dashboard' | 'tasks' | 'work' | 'messages' | 'notifications' | 'projects' | 'teams' | 'admin'

const sections: Record<Tab, { title: string; description: string; icon: string }> = {
  dashboard: { title: 'Dashboard', description: 'A clear view of your projects and team progress.', icon: '01' },
  tasks: { title: 'Tasks', description: 'Organize work and keep your project moving.', icon: '02' },
  work: { title: 'My work', description: 'Keep track of your assignments and reviews.', icon: '03' },
  messages: { title: 'Messages', description: 'Stay connected with your team.', icon: '04' },
  notifications: { title: 'Notifications', description: 'Catch up on messages and task updates.', icon: '05' },
  projects: { title: 'Projects', description: 'Manage your projects and GitHub repositories.', icon: '06' },
  teams: { title: 'Teams', description: 'Bring the right people together.', icon: '07' },
  admin: { title: 'Users', description: 'Manage access and roles across your workspace.', icon: '08' },
}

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
  const inbox = useQuery({
    queryKey: ['inbox'],
    queryFn: () => api.get<Message[]>('/api/messages/inbox'),
    enabled: !!me.data,
    refetchInterval: 15000,
  })

  if (me.isLoading) return <div className="auth-screen"><p className="muted">Connecting to your workspace...</p></div>

  if (me.error instanceof ApiError && me.error.status === 401) {
    return (
      <div className="auth-screen">
        <main className="login">
          <img src="/logo.png" alt="" />
          <span className="eyebrow">Your team workspace</span>
          <h1>Work better, together.</h1>
          <p>Projects, progress and conversations, all in one place. Sign in with GitHub to get started.</p>
          <a className="button" href={LOGIN_URL}>Continue with GitHub</a>
        </main>
      </div>
    )
  }
  if (!me.data) return (
    <div className="auth-screen">
      <main className="login">
        <span className="eyebrow">Connection problem</span>
        <h1>Unable to connect</h1>
        <p>{me.error instanceof Error ? me.error.message : 'The application could not reach the server.'}</p>
        <button className="primary" onClick={() => me.refetch()}>Try again</button>
      </main>
    </div>
  )

  const user = me.data
  const canManage = user.role === 'ADMIN' || user.role === 'TEAM_LEAD'
  const tabs: Tab[] = ['dashboard', 'tasks', 'work', 'messages', 'notifications', 'projects', 'teams']
  const unreadMessages = inbox.data?.filter((item) => !item.readAt && item.senderLogin !== 'system').length ?? 0
  if (user.role === 'ADMIN') tabs.push('admin')

  return (
    <div className="app-shell">
      <WorkspaceNotifications key={user.id} navigate={setTab} />
      <header className="topbar">
        <div className="brand">
          <img src="/logo.png" alt="" />
          <div><strong>Team Management</strong><small>Workspace</small></div>
        </div>
        <span className="nav-label">Workspace</span>
        <nav aria-label="Main navigation">
          {tabs.map((key) => (
            <button key={key} className={tab === key ? 'active' : ''} aria-current={tab === key ? 'page' : undefined} onClick={() => setTab(key)}>
              <span className="nav-icon">{sections[key].icon}</span>
              {sections[key].title}{key === 'messages' && unreadMessages ? ` (${unreadMessages})` : ''}
              {key === 'notifications' && unread.data?.unread ? ` (${unread.data.unread})` : ''}
            </button>
          ))}
        </nav>
        <div className="who">
          {user.avatarUrl && <img src={user.avatarUrl} alt="" height={24} />}
          {!user.avatarUrl && <span className="avatar-placeholder">{user.login.charAt(0).toUpperCase()}</span>}
          <span className="who-text"><strong>{user.login}</strong><small>{user.role.replaceAll('_', ' ')}</small></span>
          <button onClick={() => logout().catch((error: Error) => alert(error.message))}>Log out</button>
        </div>
      </header>
      <div className="workspace">
        <div className="workspace-header"><strong>Team workspace</strong><span>Everything your team needs, in one place</span></div>
        <main className="page">
          <div className="page-heading">
            <span className="eyebrow">Workspace / {sections[tab].title}</span>
            <h1>{sections[tab].title}</h1>
            <p>{sections[tab].description}</p>
          </div>
          {tab === 'dashboard' && <DashboardView />}
          {tab === 'tasks' && <TasksView canManage={canManage} me={user} />}
          {tab === 'work' && <MyWorkView me={user} />}
          {tab === 'messages' && <MessagesView me={user} />}
          {tab === 'notifications' && <NotificationsView navigate={setTab} />}
          {tab === 'projects' && <ProjectsView canManage={canManage} isAdmin={user.role === 'ADMIN'} />}
          {tab === 'teams' && <TeamsView canManage={canManage} isAdmin={user.role === 'ADMIN'} />}
          {tab === 'admin' && <AdminView me={user} />}
        </main>
      </div>
    </div>
  )
}
