import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { api, type ProjectDetails, type Team } from '../api'

export default function TeamsView({ canManage }: { canManage: boolean }) {
  const qc = useQueryClient()
  const [name, setName] = useState('')
  const [lead, setLead] = useState('')
  const [newMember, setNewMember] = useState<Record<number, string>>({})

  const teams = useQuery({ queryKey: ['teams'], queryFn: () => api.get<Team[]>('/api/teams') })
  const projects = useQuery({ queryKey: ['projects'], queryFn: () => api.get<ProjectDetails[]>('/api/projects') })
  const refresh = () => qc.invalidateQueries({ queryKey: ['teams'] })
  const onError = (e: Error) => alert(e.message)

  const create = useMutation({
    mutationFn: () => api.post('/api/teams', { name, leadLogin: lead || null }),
    onSuccess: () => { setName(''); setLead(''); refresh() },
    onError,
  })
  const addMember = useMutation({
    mutationFn: (v: { id: number; login: string }) => api.post(`/api/teams/${v.id}/members`, { login: v.login }),
    onSuccess: (_d, v) => { setNewMember({ ...newMember, [v.id]: '' }); refresh() },
    onError,
  })
  const removeMember = useMutation({
    mutationFn: (v: { id: number; login: string }) => api.del(`/api/teams/${v.id}/members/${v.login}`),
    onSuccess: refresh,
    onError,
  })
  const remove = useMutation({
    mutationFn: (id: number) => api.del(`/api/teams/${id}`),
    onSuccess: refresh,
    onError,
  })

  if (teams.isLoading) return <p>Loading…</p>
  if (teams.error) return <p className="bad">Could not load teams: {teams.error.message}</p>

  return (
    <>
      {projects.error && <p className="bad">Could not load linked projects: {projects.error.message}</p>}
      {teams.data?.length ? teams.data.map((t) => (
        <section key={t.id} className="detail">
          <h2>{t.name}</h2>
          <p>Lead: <strong>{t.leadLogin ?? 'none'}</strong></p>
          {projects.data && (
            <p>
              Visible linked projects:{' '}
              {projects.data.filter((project) => project.teamId === t.id).map((project) => project.name ?? `#${project.id}`).join(', ')
                || 'none'}
            </p>
          )}
          <p>
            Members:{' '}
            {t.members.length ? t.members.map((m) => (
              <span key={m} className="chip">
                {m}
                {canManage && <button onClick={() => removeMember.mutate({ id: t.id, login: m })}>×</button>}
              </span>
            )) : <span className="no">none</span>}
          </p>
          {canManage && (
            <div className="row">
              <input placeholder="GitHub login" value={newMember[t.id] ?? ''} onChange={(e) => setNewMember({ ...newMember, [t.id]: e.target.value })} />
              <button disabled={!newMember[t.id]?.trim()} onClick={() => addMember.mutate({ id: t.id, login: newMember[t.id].trim() })}>Add member</button>
              <button onClick={() => { if (confirm(`Delete team ${t.name}?`)) remove.mutate(t.id) }}>Delete team</button>
            </div>
          )}
        </section>
      )) : <p className="no">No teams available.</p>}
      {canManage && <p className="no">To link a team and add project members, open Projects, select the project name, choose its team and select Save team.</p>}

      {canManage && (
        <>
          <h2>New team</h2>
          <form className="row" onSubmit={(e) => { e.preventDefault(); if (name.trim()) create.mutate() }}>
            <input className="grow" placeholder="Team name" value={name} onChange={(e) => setName(e.target.value)} />
            <input placeholder="Lead login" value={lead} onChange={(e) => setLead(e.target.value)} />
            <button disabled={!name.trim()}>Create</button>
          </form>
        </>
      )}
    </>
  )
}
