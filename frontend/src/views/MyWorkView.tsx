import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, safeUrl, type Me, type MyTasks, type TaskItem } from '../api'
import { deadlineState, formatDeadline, sortTasks, statuses, statusLabel, taskKind } from '../taskUtils'
import { useCurrentDate } from '../useCurrentDate'

function Title({ t }: { t: TaskItem }) {
  const href = safeUrl(t.githubUrl)
  return href ? <a href={href} target="_blank" rel="noreferrer">{t.title}</a> : <>{t.title}</>
}

export default function MyWorkView({ me }: { me: Me }) {
  const qc = useQueryClient()
  const now = useCurrentDate()
  const work = useQuery({ queryKey: ['my-tasks'], queryFn: () => api.get<MyTasks>('/api/me/tasks') })
  const refresh = () => {
    qc.invalidateQueries({ queryKey: ['my-tasks'] })
    qc.invalidateQueries({ queryKey: ['project-tasks'] })
    qc.invalidateQueries({ queryKey: ['progress'] })
    qc.invalidateQueries({ queryKey: ['team'] })
    qc.invalidateQueries({ queryKey: ['activity'] })
  }
  const onError = (e: Error) => alert(e.message)

  const request = useMutation({
    mutationFn: ({ id, reviewer }: { id: number; reviewer: string }) =>
      api.post(`/api/tasks/${id}/review-request`, { reviewer }),
    onSuccess: refresh,
    onError,
  })
  const decide = useMutation({
    mutationFn: ({ id, decision, body }: { id: number; decision: string; body: string }) =>
      api.post(`/api/tasks/${id}/review-decision`, { decision, body }),
    onSuccess: refresh,
    onError,
  })
  const updateStatus = useMutation({
    mutationFn: ({ task, status }: { task: TaskItem; status: string }) =>
      api.post(`/api/projects/${task.projectId}/tasks/${task.id}/status`, { status }),
    onSuccess: refresh,
    onError,
  })

  if (work.isLoading) return <p>Loading…</p>
  if (work.error || !work.data) return <p className="bad">Failed to load: {String(work.error)}</p>

  const askReviewer = (t: TaskItem) => {
    const reviewer = prompt('Reviewer GitHub login:')
    if (reviewer) request.mutate({ id: t.id, reviewer })
  }
  const review = (t: TaskItem, decision: string) => {
    const body = decision === 'APPROVE' ? '' : prompt('Comment:')
    if (body === null) return
    decide.mutate({ id: t.id, decision, body })
  }
  const assigned = sortTasks(work.data.assigned)
  const overdue = assigned.filter((task) => deadlineState(task, now) === 'overdue').length
  const dueSoon = assigned.filter((task) => deadlineState(task, now) === 'soon').length

  return (
    <>
      <div className="work-intro"><div><span className="task-section-label">YOUR FOCUS</span>
        <h2>Good to see you, {me.login}</h2><p>Keep your assignments and reviews moving.</p></div></div>
      <div className="task-overview work-overview">
        <div className="task-stat"><span>Assigned to you</span><strong>{assigned.length}</strong><small>Open items</small></div>
        <div className="task-stat task-stat-warning"><span>Due in 7 days</span><strong>{dueSoon}</strong><small>Including today</small></div>
        <div className="task-stat task-stat-danger"><span>Overdue</span><strong>{overdue}</strong><small>Needs attention</small></div>
        <div className="task-stat"><span>Reviews waiting</span><strong>{work.data.reviewsRequested.length}</strong><small>Pull requests</small></div>
      </div>
      <div className="task-list-heading"><div><h2>Assigned to you</h2><p className="muted">Nearest deadlines first</p></div></div>
      <div className="task-table-wrap">
      <table>
        <thead><tr><th>Title</th><th>Type</th><th>Status</th><th>Deadline</th><th></th></tr></thead>
        <tbody>
          {assigned.map((t) => (
            <tr key={t.id}>
              <td><strong><Title t={t} /></strong></td>
              <td><span className="task-type">{taskKind(t.kind)}</span></td>
              <td>{t.kind === 'TASK' && t.projectId != null ? (
                <select aria-label={`Status for ${t.title}`} value={t.status ?? ''} disabled={updateStatus.isPending}
                  onChange={(event) => updateStatus.mutate({ task: t, status: event.target.value })}>
                  {!statuses.some(([value]) => value === t.status) && <option value={t.status ?? ''}>{statusLabel(t.status)}</option>}
                  {statuses.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
                </select>
              ) : <span className="badge">{statusLabel(t.status)}</span>}
                {t.reviewer && <small className="task-reference">Reviewer: {t.reviewer}</small>}</td>
              <td><span className={`task-deadline task-deadline-${deadlineState(t, now)}`}>{formatDeadline(t.deadline)}
                {deadlineState(t, now) === 'overdue' && <small>Overdue</small>}
                {deadlineState(t, now) === 'soon' && <small>Due soon</small>}</span></td>
              <td>
                {t.kind === 'PULL_REQUEST' && t.status === 'IN_REVIEW' && (
                  <button onClick={() => askReviewer(t)}>Request review</button>
                )}
              </td>
            </tr>
          ))}
          {!work.data.assigned.length && <tr><td colSpan={5} className="no">Nothing assigned.</td></tr>}
        </tbody>
      </table>
      </div>

      <div className="task-list-heading"><div><h2>Reviews waiting on you</h2><p className="muted">Help your team ship with confidence</p></div></div>
      <div className="task-table-wrap">
      <table>
        <thead><tr><th>Pull request</th><th>Author</th><th></th></tr></thead>
        <tbody>
          {work.data.reviewsRequested.map((t) => (
            <tr key={t.id}>
              <td><Title t={t} /></td>
              <td>{t.assigneeLogin}</td>
              <td>
                <button onClick={() => review(t, 'APPROVE')}>Approve</button>{' '}
                <button onClick={() => review(t, 'REQUEST_CHANGES')}>Request changes</button>{' '}
                <button onClick={() => review(t, 'COMMENT')}>Comment</button>
              </td>
            </tr>
          ))}
          {!work.data.reviewsRequested.length && <tr><td colSpan={3} className="no">No pending reviews.</td></tr>}
        </tbody>
      </table>
      </div>
    </>
  )
}
