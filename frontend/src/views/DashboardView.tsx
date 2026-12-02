import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { api, safeUrl, type MemberStatus, type Progress, type Project, type TaskItem } from '../api'

function TaskLink({ t }: { t: TaskItem }) {
  const href = safeUrl(t.githubUrl)
  return href ? <a href={href} target="_blank" rel="noreferrer">{t.title}</a> : <>{t.title}</>
}

export default function DashboardView() {
  const [selected, setSelected] = useState<number | null>(null)
  const projects = useQuery({ queryKey: ['projects'], queryFn: () => api.get<Project[]>('/api/projects') })
  const projectId = selected ?? projects.data?.[0]?.id ?? null

  const progress = useQuery({
    queryKey: ['progress', projectId],
    queryFn: () => api.get<Progress>(`/api/projects/${projectId}/progress`),
    enabled: projectId !== null,
  })
  const team = useQuery({
    queryKey: ['team', projectId],
    queryFn: () => api.get<MemberStatus[]>(`/api/projects/${projectId}/team`),
    enabled: projectId !== null,
  })

  if (projects.isLoading) return <p>Loading…</p>
  if (projects.error) return <p className="bad">Could not load projects: {projects.error.message}</p>
  if (!projects.data?.length) return <p>No projects yet. Create one in the Projects tab.</p>

  const p = progress.data
  return (
    <>
      <div className="row">
        <label>Project{' '}
          <select value={projectId ?? ''} onChange={(e) => setSelected(Number(e.target.value))}>
            {projects.data.map((x) => <option key={x.id} value={x.id}>{x.name ?? `#${x.id}`}</option>)}
          </select>
        </label>
        {p?.githubRepo && <span className="badge">{p.githubRepo}</span>}
      </div>

      {progress.error && <p className="bad">{String(progress.error)}</p>}
      {p && (
        <>
          <div className="bar" title={`${p.percentDone}% done`}><div style={{ width: `${p.percentDone}%` }} /></div>
          <div className="cards">
            <div className="card"><b>{p.percentDone}%</b>done</div>
            <div className="card"><b>{p.total}</b>total items</div>
            {Object.entries(p.byStatus).map(([s, n]) => (
              <div className="card" key={s}><b>{n}</b>{s}</div>
            ))}
            <div className="card"><b>{p.openPullRequests}</b>open PRs</div>
            <div className={`card ${p.overdue ? 'bad' : ''}`}><b>{p.overdue}</b>overdue</div>
          </div>
        </>
      )}

      <h2>Team</h2>
      {team.error && <p className="bad">Could not load team: {team.error.message}</p>}
      <table>
        <thead>
          <tr><th>Member</th><th>In progress</th><th>To do</th><th>Reviews pending</th><th>Working on</th></tr>
        </thead>
        <tbody>
          {team.data?.map((m) => (
            <tr key={m.login}>
              <td>{m.avatarUrl && <img src={m.avatarUrl} alt="" height={20} style={{ borderRadius: '50%' }} />} {m.login}
                {m.appRole && <> <span className="badge">{m.appRole}</span></>}</td>
              <td>{m.inProgress}</td>
              <td>{m.todo}</td>
              <td>{m.pendingReviews}</td>
              <td>{m.currentWork.map((t) => <div key={t.id}><TaskLink t={t} /></div>)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  )
}
