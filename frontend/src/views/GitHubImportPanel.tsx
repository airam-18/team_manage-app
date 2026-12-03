import { useMutation, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { api, safeUrl } from '../api'

interface Collaborator { id: number; login: string; avatarUrl: string | null; alreadyMember: boolean }
interface Preview { repoFullName: string; collaborators: Collaborator[] }
export interface ImportResult { members: number; issues: number; pullRequests: number }

export default function GitHubImportPanel({ projectId, onClose, onImported }: {
  projectId: number
  onClose: () => void
  onImported: (result: ImportResult) => void
}) {
  const [revision, setRevision] = useState(0)
  const [importing, setImporting] = useState(false)
  const preview = useQuery({
    queryKey: ['collaborator-preview', projectId, revision],
    queryFn: () => api.get<Preview>(`/api/github/projects/${projectId}/collaborators`),
    staleTime: Infinity,
    gcTime: 0,
    refetchOnWindowFocus: false,
    retry: false,
  })

  return (
    <section className="github-import-panel" aria-label="Review GitHub collaborators">
      <div className="github-import-heading">
        <div><h2>Review collaborators</h2><p>Choose who to add before importing issues and pull requests.</p></div>
        <button type="button" disabled={importing} onClick={onClose}>Cancel</button>
      </div>
      {preview.isLoading && <p>Loading collaborators from GitHub...</p>}
      {preview.error && <p className="bad" role="alert">Could not load collaborators: {preview.error.message}</p>}
      {preview.error && <button type="button" onClick={() => setRevision((value) => value + 1)}>Retry</button>}
      {preview.data && <CollaboratorSelection key={revision} projectId={projectId} preview={preview.data}
        onImported={onImported} onRefresh={() => setRevision((value) => value + 1)} onPendingChange={setImporting} />}
    </section>
  )
}

function CollaboratorSelection({ projectId, preview, onImported, onRefresh, onPendingChange }: {
  projectId: number
  preview: Preview
  onImported: (result: ImportResult) => void
  onRefresh: () => void
  onPendingChange: (pending: boolean) => void
}) {
  const [selected, setSelected] = useState(() => new Set(preview.collaborators.map((person) => person.id)))
  const importer = useMutation({
    mutationFn: () => api.post<ImportResult>(`/api/github/projects/${projectId}/import`, {
      repoFullName: preview.repoFullName,
      collaboratorIds: [...selected],
    }),
    onMutate: () => onPendingChange(true),
    onSuccess: onImported,
    onSettled: () => onPendingChange(false),
  })
  const toggle = (id: number, checked: boolean) => setSelected((previous) => {
    const next = new Set(previous)
    if (checked) next.add(id)
    else next.delete(id)
    return next
  })

  return (
    <>
      <p className="github-import-repo">Repository: <strong>{preview.repoFullName}</strong></p>
      <p className="github-import-explanation">Bots and contributors are excluded. Outside collaborators may appear.
        Existing project and team members are never removed, even if unchecked. Refreshing selects everyone again.</p>
      <div className="github-import-controls">
        <span>{selected.size} of {preview.collaborators.length} selected</span>
        <button type="button" disabled={importer.isPending} onClick={() => setSelected(new Set(preview.collaborators.map((person) => person.id)))}>Select all</button>
        <button type="button" disabled={importer.isPending} onClick={() => setSelected(new Set())}>Clear all</button>
        <button type="button" disabled={importer.isPending} onClick={onRefresh}>Refresh list</button>
      </div>
      <div className="github-collaborators">
        {preview.collaborators.map((person) => (
          <label key={person.id} className="github-collaborator">
            <input type="checkbox" checked={selected.has(person.id)} disabled={importer.isPending}
              onChange={(event) => toggle(person.id, event.target.checked)} />
            {safeUrl(person.avatarUrl) ? <img src={safeUrl(person.avatarUrl)} alt="" referrerPolicy="no-referrer" /> :
              <span className="github-collaborator-avatar" aria-hidden="true">{person.login.slice(0, 1).toUpperCase()}</span>}
            <span><strong>{person.login}</strong>{person.alreadyMember && <small>Already a project member</small>}</span>
          </label>
        ))}
        {!preview.collaborators.length && <p className="no">No eligible collaborators found. You can still import tasks.</p>}
      </div>
      {importer.error && <p className="bad" role="alert">Import failed: {importer.error.message} Use Refresh list if collaborators changed.</p>}
      <button type="button" className="primary" disabled={importer.isPending}
        onClick={() => importer.mutate()}>{importer.isPending ? 'Importing...' : 'Import selected and GitHub tasks'}</button>
    </>
  )
}
