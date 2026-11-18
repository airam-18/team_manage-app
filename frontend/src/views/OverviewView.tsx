import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { fetchOverview, post } from '../api'
import '../App.css'

function safeUrl(url: string) {
  return /^https?:\/\//i.test(url) ? url : undefined
}

export default function OverviewView() {
  const qc = useQueryClient()
  const { data, isLoading, error } = useQuery({
    queryKey: ['overview'],
    queryFn: fetchOverview,
  })
  const action = useMutation({
    mutationFn: ({ path, body }: { path: string; body: unknown }) => post(path, body),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['overview'] }),
    onError: (e) => alert(String(e)),
  })

  const connect = (id: number) => {
    const repoFullName = prompt('Repository (owner/name):')
    if (!repoFullName) return
    const webhookSecret = prompt('Webhook secret:') ?? ''
    action.mutate({ path: `/api/projects/${id}/github/connect`, body: { repoFullName, webhookSecret } })
  }
  const linkPr = (id: number) => {
    const pullRequestUrl = prompt('Pull request URL:')
    if (pullRequestUrl) action.mutate({ path: `/api/tasks/${id}/pull-request`, body: { pullRequestUrl } })
  }
  const review = (id: number) => {
    const reviewer = prompt('Reviewer GitHub login:')
    if (reviewer) action.mutate({ path: `/api/tasks/${id}/review`, body: { reviewer } })
  }

  if (isLoading) return <p>Loading…</p>
  if (error || !data) return <p>Failed to load: {String(error)}</p>

  return (
    <main className="page">
      <h1>Team Management</h1>

      <h2>Projects</h2>
      <table>
        <thead>
          <tr><th>ID</th><th>Name</th><th>Repository</th><th>GitHub</th><th></th></tr>
        </thead>
        <tbody>
          {data.projects.map((p) => (
            <tr key={p.id}>
              <td>{p.id}</td>
              <td>{p.name}</td>
              <td>{p.githubRepo}</td>
              <td className={p.connected ? 'ok' : 'no'}>
                {p.connected ? 'Connected' : 'Not connected'}
              </td>
              <td><button onClick={() => connect(p.id)}>Connect repo</button></td>
            </tr>
          ))}
        </tbody>
      </table>

      <h2>Tasks</h2>
      <table>
        <thead>
          <tr><th>ID</th><th>Title</th><th>Status</th><th>Pull request</th><th>Review</th><th></th></tr>
        </thead>
        <tbody>
          {data.tasks.map((t) => (
            <tr key={t.id}>
              <td>{t.id}</td>
              <td>{t.title}</td>
              <td>{t.status}</td>
              <td>
                {t.pullRequestUrl && (
                  <a href={safeUrl(t.pullRequestUrl)}>{t.pullRequestUrl}</a>
                )}
              </td>
              <td className={t.reviewRequested ? 'ok' : 'no'}>
                {t.reviewRequested ? `Requested from ${t.reviewer ?? '?'}` : 'None'}
              </td>
              <td>
                <button onClick={() => linkPr(t.id)}>Link PR</button>{' '}
                <button onClick={() => review(t.id)}>Request review</button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </main>
  )
}
