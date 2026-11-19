import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import {
  api,
  type ActivityEvent,
  type Me,
  type ProjectDetails,
  type ProjectMemberInfo,
  type ReviewRecord,
} from '../api'

const ROLES: Me['role'][] = ['ADMIN', 'TEAM_LEAD', 'DEVELOPER', 'CODE_REVIEWER']

export default function ProjectDetail({ project, canManage }: { project: ProjectDetails; canManage: boolean }) {
  const qc = useQueryClient()
  const id = project.id
  const [start, setStart] = useState(project.startDate ?? '')
  const [due, setDue] = useState(project.dueDate ?? '')
  const [description, setDescription] = useState(project.description ?? '')

  const members = useQuery({ queryKey: ['members', id], queryFn: () => api.get<ProjectMemberInfo[]>(`/api/projects/${id}/members`) })
  const activity = useQuery({ queryKey: ['activity', id], queryFn: () => api.get<ActivityEvent[]>(`/api/projects/${id}/activity`) })
  const reviews = useQuery({ queryKey: ['reviews', id], queryFn: () => api.get<ReviewRecord[]>(`/api/projects/${id}/reviews`) })

  const onError = (e: Error) => alert(e.message)
  const save = useMutation({
    mutationFn: () =>
      api.put(`/api/projects/${id}`, {
        name: project.name,
        description,
        teamId: project.teamId ?? null,
        startDate: start || null,
        dueDate: due || null,
      }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['projects'] }),
    onError,
  })
  const setRole = useMutation({
    mutationFn: (v: { login: string; role: string }) => api.put(`/api/projects/${id}/members/${v.login}/role`, { role: v.role }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['members', id] }),
    onError,
  })

  return (
    <section className="detail">
      <h2>{project.name}</h2>
      <p>Owner: <strong>{project.ownerLogin ?? 'unassigned'}</strong></p>

      <div className="row">
        <label>Start <input type="date" disabled={!canManage} value={start} onChange={(e) => setStart(e.target.value)} /></label>
        <label>Due <input type="date" disabled={!canManage} value={due} onChange={(e) => setDue(e.target.value)} /></label>
        <input className="grow" placeholder="Description" disabled={!canManage} value={description} onChange={(e) => setDescription(e.target.value)} />
        {canManage && <button disabled={save.isPending} onClick={() => save.mutate()}>Save</button>}
      </div>

      <h3>Members</h3>
      <table>
        <thead><tr><th>Login</th><th>Project role</th></tr></thead>
        <tbody>
          {members.data?.map((m) => (
            <tr key={m.id}>
              <td>{m.login}</td>
              <td>
                {canManage ? (
                  <select value={m.projectRole} onChange={(e) => setRole.mutate({ login: m.login, role: e.target.value })}>
                    {ROLES.map((r) => <option key={r}>{r}</option>)}
                  </select>
                ) : m.projectRole}
              </td>
            </tr>
          ))}
        </tbody>
      </table>

      <h3>Review history</h3>
      {reviews.data?.length ? (
        <table>
          <thead><tr><th>Task</th><th>Requested by</th><th>Reviewer</th><th>State</th><th>Requested</th><th>Decided</th></tr></thead>
          <tbody>
            {reviews.data.map((r) => (
              <tr key={r.id}>
                <td>#{r.taskId}</td>
                <td>{r.requestedBy}</td>
                <td>{r.reviewer}</td>
                <td>{r.state}</td>
                <td>{new Date(r.requestedAt).toLocaleString()}</td>
                <td>{r.decidedAt ? new Date(r.decidedAt).toLocaleString() : '—'}</td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : <p className="no">No reviews yet.</p>}

      <h3>Activity</h3>
      {activity.data?.length ? (
        <ul className="feed">
          {activity.data.map((a) => (
            <li key={a.id}>
              <small>{new Date(a.createdAt).toLocaleString()}</small> <strong>{a.actor ?? 'system'}</strong> {a.summary}
            </li>
          ))}
        </ul>
      ) : <p className="no">No activity yet.</p>}
    </section>
  )
}
