import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { api, safeUrl, type Project, type ProjectMemberInfo, type TaskItem } from '../api'

const statuses = [
  ['TODO', 'To do'],
  ['IN_PROGRESS', 'In progress'],
  ['IN_REVIEW', 'In review'],
  ['DONE', 'Done'],
] as const

interface ImportResult { members: number; issues: number; pullRequests: number }

function ProjectTasks({ project, canManage }: { project: Project; canManage: boolean }) {
  const qc = useQueryClient()
  const [title, setTitle] = useState('')
  const [assignee, setAssignee] = useState('')
  const [deadline, setDeadline] = useState('')
  const [message, setMessage] = useState('')
  const [editing, setEditing] = useState<{ id: number; title: string; assignee: string; deadline: string } | null>(null)
  const [importMessage, setImportMessage] = useState('')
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
    onSuccess: () => { setMessage('Task status updated.'); refresh() },
    onError: (error: Error) => setMessage(error.message),
  })
  const edit = useMutation({
    mutationFn: (values: { id: number; title: string; assignee: string; deadline: string }) =>
      api.put<TaskItem>(`/api/projects/${id}/tasks/${values.id}`, {
        title: values.title.trim(),
        assigneeLogin: values.assignee || null,
        deadline: values.deadline || null,
      }),
    onSuccess: () => { setEditing(null); setMessage('Task updated.'); refresh() },
    onError: (error: Error) => setMessage(error.message),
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

  return (
    <>
      <section className="detail task-form">
        <h2>New task</h2>
        <p>Create a task for your project and assign it to a team member.</p>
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
            <button className="primary" disabled={!title.trim() || create.isPending}>Create task</button>
          </div>
        </form>
        {members.error && <p className="bad">Could not load assignees: {members.error.message}</p>}
        {message && <p role="status">{message}</p>}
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
        {tasks.data && <span className="badge">{tasks.data.length} items</span>}
      </div>
      {importMessage && <p role="status" className={importGithub.isError ? 'bad' : 'ok'}>{importMessage}</p>}
      <p className="muted">Imported issues and pull requests are read-only here; update them on GitHub.</p>
      {tasks.isLoading && <p>Loading tasks...</p>}
      {tasks.error && <p className="bad">Could not load tasks: {tasks.error.message}</p>}
      {tasks.data && (
        <table>
          <thead><tr><th>Task</th><th>Type</th><th>Assignee</th><th>Deadline</th><th>Status</th><th>Actions</th></tr></thead>
          <tbody>
            {tasks.data.map((task) => {
              const href = safeUrl(task.githubUrl)
              const isEditing = editing?.id === task.id
              return (
                <tr key={task.id}>
                  <td>{isEditing ? (
                    <input aria-label="Task title" maxLength={255} value={editing.title}
                      onChange={(event) => setEditing({ ...editing, title: event.target.value })} />
                  ) : href ? <a href={href} target="_blank" rel="noreferrer">{task.title}</a> : task.title}</td>
                  <td>{task.kind === 'TASK' ? 'Task' : task.kind === 'PULL_REQUEST' ? 'Pull request' : task.kind ?? '—'}</td>
                  <td>{isEditing ? (
                    <select aria-label="Task assignee" value={editing.assignee}
                      disabled={members.isLoading || !!members.error}
                      onChange={(event) => setEditing({ ...editing, assignee: event.target.value })}>
                      <option value="">Unassigned</option>
                      {editing.assignee && !members.data?.some((member) => member.login === editing.assignee) &&
                        <option value={editing.assignee}>{editing.assignee}</option>}
                      {members.data?.map((member) => <option key={member.id} value={member.login}>{member.login}</option>)}
                    </select>
                  ) : task.assigneeLogin ?? 'Unassigned'}</td>
                  <td className={task.overdue ? 'bad' : ''}>{isEditing ? (
                    <input aria-label="Task deadline" type="date" value={editing.deadline}
                      onChange={(event) => setEditing({ ...editing, deadline: event.target.value })} />
                  ) : <>{task.deadline ?? '—'}{task.overdue && ' (overdue)'}</>}</td>
                  <td>
                    {task.kind === 'TASK' ? (
                      <select aria-label={`Status for ${task.title}`} value={task.status ?? ''}
                        disabled={update.isPending}
                        onChange={(event) => { setMessage(''); update.mutate({ taskId: task.id, status: event.target.value }) }}>
                        {!statuses.some(([value]) => value === task.status) && <option value={task.status ?? ''}>{task.status ?? 'Unknown'}</option>}
                        {statuses.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
                      </select>
                    ) : <span className="badge">{statuses.find(([value]) => value === task.status)?.[1] ?? task.status ?? 'Unknown'}</span>}
                  </td>
                  <td>
                    {isEditing ? (
                      <div className="row task-actions">
                        <button disabled={!editing.title.trim() || edit.isPending || !!members.error || members.isLoading}
                          onClick={() => { setMessage(''); edit.mutate(editing) }}>Save</button>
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
            {!tasks.data.length && <tr><td colSpan={6} className="no">No tasks yet. Create one above.</td></tr>}
          </tbody>
        </table>
      )}
    </>
  )
}

export default function TasksView({ canManage }: { canManage: boolean }) {
  const [selected, setSelected] = useState<number | null>(null)
  const projects = useQuery({ queryKey: ['projects'], queryFn: () => api.get<Project[]>('/api/projects') })
  if (projects.isLoading) return <p>Loading projects...</p>
  if (projects.error) return <p className="bad">Could not load projects: {projects.error.message}</p>
  if (!projects.data?.length) return <p>No projects yet. Create one in the Projects tab.</p>
  const project = projects.data.find((item) => item.id === selected) ?? projects.data[0]
  return (
    <>
      <label>Project{' '}
        <select value={project.id} onChange={(event) => setSelected(Number(event.target.value))}>
          {projects.data.map((item) => <option key={item.id} value={item.id}>{item.name ?? `#${item.id}`}</option>)}
        </select>
      </label>
      <ProjectTasks key={project.id} project={project} canManage={canManage} />
    </>
  )
}
