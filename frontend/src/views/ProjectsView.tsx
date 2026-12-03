import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { api, type ProjectDetails as Project } from '../api'
import ProjectDetail from './ProjectDetail'

interface ImportResult { members: number; issues: number; pullRequests: number }

export default function ProjectsView({ canManage, isAdmin }: { canManage: boolean; isAdmin: boolean }) {
  const qc = useQueryClient()
  const [name, setName] = useState('')
  const [repo, setRepo] = useState('')
  const [secret, setSecret] = useState('')
  const [result, setResult] = useState<string>('')
  const [selected, setSelected] = useState<number | null>(null)

  const projects = useQuery({ queryKey: ['projects'], queryFn: () => api.get<Project[]>('/api/projects') })
  const repos = useQuery({
    queryKey: ['repos'],
    queryFn: () => api.get<string[]>('/api/github/repos'),
    enabled: canManage,
  })

  const onError = (e: Error) => alert(e.message)
  const refresh = () => qc.invalidateQueries()

  const create = useMutation({
    mutationFn: () => api.post('/api/projects', { name }),
    onSuccess: () => { setName(''); refresh() },
    onError,
  })
  const connect = useMutation({
    mutationFn: (id: number) => api.post(`/api/projects/${id}/github/connect`, { repoFullName: repo, webhookSecret: secret }),
    onSuccess: (_response, id) => {
      setRepo('')
      setSecret('')
      setResult('Repository connected. Importing collaborators, issues and pull requests...')
      refresh()
      importer.mutate(id)
    },
    onError: (e: Error) => setResult(`Connection failed: ${e.message}`),
  })
  const importer = useMutation({
    mutationFn: (id: number) => api.post<ImportResult>(`/api/github/projects/${id}/import`),
    onSuccess: (r) => {
      setResult(`Imported ${r.members} members, ${r.issues} issues, ${r.pullRequests} pull requests.`)
      refresh()
    },
    onError: (e: Error) => {
      setResult(`Import failed: ${e.message}. If the repository is connected, use Import from GitHub to retry.`)
      refresh()
    },
  })

  const selectedProject = projects.data?.find((p) => p.id === selected)

  if (projects.isLoading) return <p>Loading…</p>
  if (projects.error) return <p className="bad">Could not load projects: {projects.error.message}</p>

  return (
    <>
      <table>
        <thead><tr><th>Name</th><th>Repository</th><th></th></tr></thead>
        <tbody>
          {projects.data?.map((p) => (
            <tr key={p.id}>
              <td><button className="link" onClick={() => setSelected(p.id)}>{p.name}</button></td>
              <td className={p.githubRepo ? 'ok' : 'no'}>{p.githubRepo ?? 'Not connected'}</td>
              <td>
                {canManage && (
                  <>
                    {!p.githubRepo && (
                      <button disabled={!repo || connect.isPending || importer.isPending} onClick={() => connect.mutate(p.id)}>
                        Connect to {repo || 'repo (fill below)'}
                      </button>
                    )}
                    {p.githubRepo && (
                      <button disabled={importer.isPending || connect.isPending} onClick={() => importer.mutate(p.id)}>
                        {importer.isPending ? 'Importing…' : 'Import from GitHub'}
                      </button>
                    )}
                  </>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      {result && <p className="ok">{result}</p>}
      {selectedProject && <ProjectDetail key={selectedProject.id} project={selectedProject} canManage={canManage} isAdmin={isAdmin} />}

      {canManage ? (
        <>
          <h2>New project</h2>
          <form className="row" onSubmit={(e) => { e.preventDefault(); if (name.trim()) create.mutate() }}>
            <input className="grow" placeholder="Project name" value={name} onChange={(e) => setName(e.target.value)} />
            <button disabled={!name.trim()}>Create</button>
          </form>

          <h2>Connect a repository</h2>
          {repos.error && <p className="bad">Could not load repositories: {repos.error.message}</p>}
          <div className="row">
            <input className="grow" list="repos" placeholder="owner/name" value={repo} onChange={(e) => setRepo(e.target.value)} />
            <datalist id="repos">{repos.data?.map((r) => <option key={r} value={r} />)}</datalist>
            <input type="password" aria-label="Webhook secret (optional)" placeholder="Webhook secret (optional)" value={secret} onChange={(e) => setSecret(e.target.value)} />
          </div>
          <p className="no">
            Then press “Connect” on a project above to import its GitHub data. Select the project name
            to link or create a team. For live GitHub updates, configure a webhook
            with the same secret and a publicly reachable URL ending in <code>/api/webhooks/github</code>.
            Select JSON and pull request and review events. Import works without a webhook.
          </p>
        </>
      ) : (
        <p className="no">Only admins and team leads can create or connect projects.</p>
      )}
    </>
  )
}
