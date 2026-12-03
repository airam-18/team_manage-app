import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { api, safeUrl, type Me, type Project, type ProjectMemberInfo, type TaskItem } from '../api'
import { deadlineState, formatDeadline, sortTasks, statuses, statusLabel, taskKind } from '../taskUtils'
import { useCurrentDate } from '../useCurrentDate'

interface ImportResult { members: number; issues: number; pullRequests: number }

function ProjectTasks({ project, canManage, me }: { project: Project; canManage: boolean; me: Me }) {
  const qc = useQueryClient()
  const [title, setTitle] = useState('')
  const [assignee, setAssignee] = useState('')
  const [deadline, setDeadline] = useState('')
  const [message, setMessage] = useState('')
  const [taskMessage, setTaskMessage] = useState<{ text: string; error: boolean } | null>(null)
  const [editing, setEditing] = useState<{ id: number; title: string; assignee: string; deadline: string } | null>(null)
  const [importMessage, setImportMessage] = useState('')
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('all')
  const [assigneeFilter, setAssigneeFilter] = useState('all')
  const [deadlineFilter, setDeadlineFilter] = useState('all')
  const now = useCurrentDate()
  const id = project.id

  const tasks = useQuery({
    queryKey: ['project-tasks', id],
    queryFn: () => api.get<TaskItem[]>(`/api/projects/${id}/tasks`),
  })
  const members = useQuery({
    queryKey: ['members', id],
    queryFn: () => api.get<ProjectMemberInfo[]>(`/api/projects/${id}/members`),
  })
  const refresh = () => {
    qc.invalidateQueries({ queryKey: ['project-tasks', id] })
    qc.invalidateQueries({ queryKey: ['progress', id] })
    qc.invalidateQueries({ queryKey: ['team', id] })
    qc.invalidateQueries({ queryKey: ['my-tasks'] })
    qc.invalidateQueries({ queryKey: ['activity', id] })
  }
  const create = useMutation({
    mutationFn: () => api.post<TaskItem>(`/api/projects/${id}/tasks`, {
      title: title.trim(),
      assigneeLogin: assignee || null,
      deadline: deadline || null,
    }),
    onSuccess: () => {
      setTitle('')
      setAssignee('')
      setDeadline('')
      setMessage('Task created.')
      refresh()
    },
    onError: (error: Error) => setMessage(error.message),
  })
  const update = useMutation({
    mutationFn: ({ taskId, status }: { taskId: number; status: string }) =>
      api.post<TaskItem>(`/api/projects/${id}/tasks/${taskId}/status`, { status }),
    onSuccess: () => { setTaskMessage({ text: 'Task status updated.', error: false }); refresh() },
    onError: (error: Error) => setTaskMessage({ text: `Could not update task status: ${error.message}`, error: true }),
  })
  const edit = useMutation({
    mutationFn: (values: { id: number; title: string; assignee: string; deadline: string }) =>
      api.put<TaskItem>(`/api/projects/${id}/tasks/${values.id}`, {
        title: values.title.trim(),
        assigneeLogin: values.assignee || null,
        deadline: values.deadline || null,
      }),
    onSuccess: () => { setEditing(null); setTaskMessage({ text: 'Task updated.', error: false }); refresh() },
    onError: (error: Error) => setTaskMessage({ text: `Could not update task: ${error.message}`, error: true }),
  })
  const importGithub = useMutation({
    mutationFn: () => api.post<ImportResult>(`/api/github/projects/${id}/import`),
    onSuccess: (result) => {
      setImportMessage(`Imported ${result.issues} issues and ${result.pullRequests} pull requests; ${result.members} collaborators synced.`)
      refresh()
      qc.invalidateQueries({ queryKey: ['members', id] })
      qc.invalidateQueries({ queryKey: ['teams'] })
    },
    onError: (error: Error) => setImportMessage(`GitHub import failed: ${error.message}`),
  })
  const allTasks = tasks.data ?? []
  const overdue = allTasks.filter((task) => deadlineState(task, now) === 'overdue').length
  const dueSoon = allTasks.filter((task) => deadlineState(task, now) === 'soon').length
  const active = allTasks.filter((task) => task.status !== 'DONE').length
  const assignees = [...new Set(allTasks.flatMap((task) => task.assigneeLogin ? [task.assigneeLogin] : []))]
    .sort((a, b) => a.localeCompare(b))
  const visibleTasks = sortTasks(allTasks.filter((task) => {
    const term = search.trim().toLowerCase()
    const matchesSearch = !term || [task.title, task.assigneeLogin, task.githubNumber?.toString()]
      .some((value) => value?.toLowerCase().includes(term))
    const matchesStatus = statusFilter === 'all' || task.status === statusFilter
    const matchesAssignee = assigneeFilter === 'all'
      || (assigneeFilter === 'unassigned' ? !task.assigneeLogin : task.assigneeLogin?.toLowerCase() === assigneeFilter.slice(6).toLowerCase())
    const matchesDeadline = deadlineFilter === 'all' || deadlineState(task, now) === deadlineFilter
    return matchesSearch && matchesStatus && matchesAssignee && matchesDeadline
  }))
  const hasFilters = !!search || statusFilter !== 'all' || assigneeFilter !== 'all' || deadlineFilter !== 'all'
  const clearFilters = () => { setSearch(''); setStatusFilter('all'); setAssigneeFilter('all'); setDeadlineFilter('all') }

  return (
    <>
      {tasks.data && (
        <div className="task-overview" aria-label="Project task summary">
          <div className="task-stat"><span>Open tasks</span><strong>{active}</strong><small>Across this project</small></div>
          <div className="task-stat task-stat-warning"><span>Due in 7 days</span><strong>{dueSoon}</strong><small>Including today</small></div>
          <div className="task-stat task-stat-danger"><span>Overdue</span><strong>{overdue}</strong><small>Needs attention</small></div>
          <div className="task-stat task-stat-success"><span>Completed</span><strong>{allTasks.filter((task) => task.status === 'DONE').length}</strong><small>Ready to celebrate</small></div>
        </div>
      )}
      <section className="detail task-form">
        <div className="task-form-heading"><div><span className="task-section-label">PLAN YOUR WORK</span>
          <h2>Create a task</h2><p>Give the work an owner and a deadline. Assignees must be project members.</p></div></div>
        <form onSubmit={(event) => { event.preventDefault(); if (title.trim()) { setMessage(''); create.mutate() } }}>
          <div className="task-fields">
            <label>Task title
              <input required maxLength={255} placeholder="What needs to be done?" value={title}
                onChange={(event) => setTitle(event.target.value)} />
            </label>
            <label>Assignee
              <select value={assignee} onChange={(event) => setAssignee(event.target.value)} disabled={members.isLoading || !!members.error}>
                <option value="">Unassigned</option>
                {members.data?.map((member) => <option key={member.id} value={member.login}>{member.login}</option>)}
              </select>
            </label>
            <label>Deadline
              <input type="date" value={deadline} onChange={(event) => setDeadline(event.target.value)} />
            </label>
            <button className="primary" disabled={!title.trim() || create.isPending}>{create.isPending ? 'Creating...' : 'Create task'}</button>
          </div>
        </form>
        {members.error && <p className="bad">Could not load assignees: {members.error.message}</p>}
        {message && <p role="status" className={create.isError ? 'bad' : 'ok'}>{message}</p>}
      </section>

      <div className="task-list-heading">
        <div>
          <h2>Project tasks</h2>
          <p className="muted">
            {project.githubRepo
              ? `GitHub repository: ${project.githubRepo}. Import to refresh issues and pull requests.`
              : 'Connect a GitHub repository in Projects to import issues and pull requests.'}
          </p>
        </div>
        {canManage && project.githubRepo && (
          <button disabled={importGithub.isPending}
            onClick={() => { setImportMessage(''); importGithub.mutate() }}>
            {importGithub.isPending ? 'Importing...' : 'Import from GitHub'}
          </button>
        )}
      </div>
      {importMessage && <p role="status" className={importGithub.isError ? 'bad' : 'ok'}>{importMessage}</p>}
      {taskMessage && <p role="status" className={taskMessage.error ? 'bad' : 'ok'}>{taskMessage.text}</p>}
      <p className="muted">Imported issues and pull requests are read-only here; update them on GitHub.</p>
      {tasks.isLoading && <p>Loading tasks...</p>}
      {tasks.error && <p className="bad">Could not load tasks: {tasks.error.message}</p>}
      {tasks.data && (
        <>
        <div className="task-filters" aria-label="Filter project tasks">
          <label className="task-search">Search
            <input type="search" placeholder="Title, assignee or GitHub number" value={search} onChange={(event) => setSearch(event.target.value)} />
          </label>
          <label>Status
            <select value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)}>
              <option value="all">All statuses</option>
              {statuses.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select>
          </label>
          <label>Assignee
            <select value={assigneeFilter} onChange={(event) => setAssigneeFilter(event.target.value)}>
              <option value="all">Everyone</option>
              <option value={`login:${me.login}`}>Assigned to me</option>
              <option value="unassigned">Unassigned</option>
              {assignees.filter((login) => login.toLowerCase() !== me.login.toLowerCase()).map((login) => <option key={login} value={`login:${login}`}>{login}</option>)}
            </select>
          </label>
          <label>Deadline
            <select value={deadlineFilter} onChange={(event) => setDeadlineFilter(event.target.value)}>
              <option value="all">Any deadline</option>
              <option value="overdue">Overdue</option>
              <option value="soon">Due in 7 days</option>
              <option value="none">No deadline</option>
            </select>
          </label>
          {hasFilters && <button type="button" className="task-clear" onClick={clearFilters}>Clear filters</button>}
        </div>
        <div className="task-results"><span>{visibleTasks.length} of {allTasks.length} tasks</span><span>Open tasks by nearest deadline</span></div>
        <div className="task-table-wrap"><table className="task-table">
          <thead><tr><th>Task</th><th>Type</th><th>Assignee</th><th>Deadline</th><th>Status</th><th>Actions</th></tr></thead>
          <tbody>
            {visibleTasks.map((task) => {
              const href = safeUrl(task.githubUrl)
              const isEditing = editing?.id === task.id
              const due = deadlineState(task, now)
              return (
                <tr key={task.id}>
                  <td>{isEditing ? (
                    <input aria-label="Task title" maxLength={255} value={editing.title}
                      onChange={(event) => setEditing({ ...editing, title: event.target.value })} />
                  ) : <><strong>{href ? <a href={href} target="_blank" rel="noreferrer">{task.title}</a> : task.title}</strong>
                    {task.githubNumber != null && <small className="task-reference">GitHub #{task.githubNumber}</small>}</>}</td>
                  <td><span className="task-type">{taskKind(task.kind)}</span></td>
                  <td>{isEditing ? (
                    <select aria-label="Task assignee" value={editing.assignee}
                      disabled={members.isLoading || !!members.error}
                      onChange={(event) => setEditing({ ...editing, assignee: event.target.value })}>
                      <option value="">Unassigned</option>
                      {editing.assignee && !members.data?.some((member) => member.login === editing.assignee) &&
                        <option value={editing.assignee}>{editing.assignee}</option>}
                      {members.data?.map((member) => <option key={member.id} value={member.login}>{member.login}</option>)}
                    </select>
                  ) : task.assigneeLogin ? <span className="task-person"><span aria-hidden="true">{task.assigneeLogin.slice(0, 1).toUpperCase()}</span>{task.assigneeLogin}</span> : <span className="no">Unassigned</span>}</td>
                  <td>{isEditing ? (
                    <input aria-label="Task deadline" type="date" value={editing.deadline}
                      onChange={(event) => setEditing({ ...editing, deadline: event.target.value })} />
                  ) : <span className={`task-deadline task-deadline-${due}`}>{formatDeadline(task.deadline)}
                    {due === 'overdue' && <small>Overdue</small>}
                    {due === 'soon' && <small>Due soon</small>}</span>}</td>
                  <td>
                    {task.kind === 'TASK' ? (
                      <select aria-label={`Status for ${task.title}`} value={task.status ?? ''}
                        disabled={update.isPending}
                        onChange={(event) => { setTaskMessage(null); update.mutate({ taskId: task.id, status: event.target.value }) }}>
                        {!statuses.some(([value]) => value === task.status) && <option value={task.status ?? ''}>{task.status ?? 'Unknown'}</option>}
                        {statuses.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
                      </select>
                    ) : <span className="badge">{statusLabel(task.status)}</span>}
                  </td>
                  <td>
                    {isEditing ? (
                      <div className="row task-actions">
                        <button disabled={!editing.title.trim() || edit.isPending || !!members.error || members.isLoading}
                          onClick={() => { setTaskMessage(null); edit.mutate(editing) }}>{edit.isPending ? 'Saving...' : 'Save'}</button>
                        <button disabled={edit.isPending} onClick={() => setEditing(null)}>Cancel</button>
                      </div>
                    ) : task.kind === 'TASK' && (
                      <button disabled={edit.isPending} onClick={() => setEditing({
                        id: task.id, title: task.title ?? '', assignee: task.assigneeLogin ?? '', deadline: task.deadline ?? '',
                      })}>Edit</button>
                    )}
                  </td>
                </tr>
              )
            })}
            {!visibleTasks.length && <tr><td colSpan={6} className="task-empty">
              {hasFilters ? 'No tasks match these filters. Try clearing them.' : 'No tasks yet. Create one above or import from GitHub.'}
            </td></tr>}
          </tbody>
        </table></div>
        </>
      )}
    </>
  )
}

export default function TasksView({ canManage, me }: { canManage: boolean; me: Me }) {
  const [selected, setSelected] = useState<number | null>(null)
  const projects = useQuery({ queryKey: ['projects'], queryFn: () => api.get<Project[]>('/api/projects') })
  if (projects.isLoading) return <p>Loading projects...</p>
  if (projects.error) return <p className="bad">Could not load projects: {projects.error.message}</p>
  if (!projects.data?.length) return <p>No projects yet. Create one in the Projects tab.</p>
  const project = projects.data.find((item) => item.id === selected) ?? projects.data[0]
  return (
    <>
      <label className="task-project-picker">Project{' '}
        <select value={project.id} onChange={(event) => setSelected(Number(event.target.value))}>
          {projects.data.map((item) => <option key={item.id} value={item.id}>{item.name ?? `#${item.id}`}</option>)}
        </select>
      </label>
      <ProjectTasks key={project.id} project={project} canManage={canManage} me={me} />
    </>
  )
}
