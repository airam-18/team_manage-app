import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, safeUrl, type Me, type MyTasks, type TaskItem } from '../api'

function Title({ t }: { t: TaskItem }) {
  const href = safeUrl(t.githubUrl)
  return href ? <a href={href} target="_blank" rel="noreferrer">{t.title}</a> : <>{t.title}</>
}

export default function MyWorkView({ me }: { me: Me }) {
  const qc = useQueryClient()
  const work = useQuery({ queryKey: ['my-tasks'], queryFn: () => api.get<MyTasks>('/api/me/tasks') })
  const refresh = () => qc.invalidateQueries({ queryKey: ['my-tasks'] })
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

  if (work.isLoading) return <p>Loading…</p>
  if (work.error || !work.data) return <p className="bad">Failed to load: {String(work.error)}</p>

  const askReviewer = (t: TaskItem) => {
    const reviewer = prompt('Reviewer GitHub login:')
    if (reviewer) request.mutate({ id: t.id, reviewer })
  }
  const review = (t: TaskItem, decision: string) => {
    const body = decision === 'APPROVE' ? '' : (prompt('Comment:') ?? '')
    decide.mutate({ id: t.id, decision, body })
  }

  return (
    <>
      <h2>Assigned to {me.login}</h2>
      <table>
        <thead><tr><th>Title</th><th>Type</th><th>Status</th><th>Deadline</th><th></th></tr></thead>
        <tbody>
          {work.data.assigned.map((t) => (
            <tr key={t.id}>
              <td><Title t={t} /></td>
              <td>{t.kind}</td>
              <td>{t.status}{t.reviewer && <> · review: {t.reviewer}</>}</td>
              <td className={t.overdue ? 'bad' : ''}>{t.deadline ?? ''}{t.overdue && ' (overdue)'}</td>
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

      <h2>Reviews waiting on you</h2>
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
    </>
  )
}
