import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import {
  api,
  type ActivityEvent,
  type Me,
  type ProjectDetails,
  type ProjectMemberInfo,
  type ReviewRecord,
  type Team,
} from '../api'

const ROLES: Me['role'][] = ['ADMIN', 'TEAM_LEAD', 'DEVELOPER', 'CODE_REVIEWER']

export default function ProjectDetail({ project, canManage, isAdmin }: { project: ProjectDetails; canManage: boolean; isAdmin: boolean }) {
  const qc = useQueryClient()
  const id = project.id
  const [start, setStart] = useState(project.startDate ?? '')
  const [due, setDue] = useState(project.dueDate ?? '')
  const [description, setDescription] = useState(project.description ?? '')
  const [teamChoice, setTeamChoice] = useState(project.teamId?.toString() ?? '')
  const [newTeamName, setNewTeamName] = useState(project.name ? `${project.name} team` : '')
  const [teamNotice, setTeamNotice] = useState('')
  const [memberId, setMemberId] = useState('')
  const [memberNotice, setMemberNotice] = useState('')

  const members = useQuery({ queryKey: ['members', id], queryFn: () => api.get<ProjectMemberInfo[]>(`/api/projects/${id}/members`) })
  const activity = useQuery({ queryKey: ['activity', id], queryFn: () => api.get<ActivityEvent[]>(`/api/projects/${id}/activity`) })
  const reviews = useQuery({ queryKey: ['reviews', id], queryFn: () => api.get<ReviewRecord[]>(`/api/projects/${id}/reviews`) })
  const teams = useQuery({ queryKey: ['teams'], queryFn: () => api.get<Team[]>('/api/teams') })
  const appUsers = useQuery({ queryKey: ['users'], queryFn: () => api.get<Me[]>('/api/users'), enabled: isAdmin })
  const availableUsers = appUsers.data?.filter((user) =>
    !members.data?.some((member) => member.login.toLowerCase() === user.login.toLowerCase())) ?? []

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
  const addMember = useMutation({
    mutationFn: (userId: number) => api.post<ProjectMemberInfo>(`/api/projects/${id}/members`, { userId }),
    onSuccess: (member) => {
      setMemberId('')
      setMemberNotice(`${member.login} was added to the project.`)
      qc.invalidateQueries({ queryKey: ['members', id] })
      qc.invalidateQueries({ queryKey: ['team', id] })
      qc.invalidateQueries({ queryKey: ['teams'] })
      qc.invalidateQueries({ queryKey: ['activity', id] })
    },
    onError: (e: Error) => setMemberNotice(`Could not add member: ${e.message}`),
  })
  const refreshTeams = () => {
    qc.invalidateQueries({ queryKey: ['projects'] })
    qc.invalidateQueries({ queryKey: ['teams'] })
  }
  const assignTeam = useMutation({
    mutationFn: () => api.put<ProjectDetails>(`/api/projects/${id}/team`, {
      teamId: teamChoice ? Number(teamChoice) : null,
    }),
    onSuccess: () => {
      setTeamNotice(teamChoice ? 'Team updated. Project members were added to the selected team.' : 'Team unlinked. Existing members were kept.')
      refreshTeams()
    },
    onError: (e: Error) => setTeamNotice(e.message),
  })
  const createTeam = useMutation({
    mutationFn: () => api.post<ProjectDetails>(`/api/projects/${id}/team`, { name: newTeamName.trim() }),
    onSuccess: (updated) => {
      setTeamChoice(updated.teamId?.toString() ?? '')
      setTeamNotice('Team created and project members added.')
      refreshTeams()
    },
    onError: (e: Error) => setTeamNotice(e.message),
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

      <h3>Project team</h3>
      <p>Project members are added to the linked team when you import from GitHub. Existing team members are kept.</p>
      {teams.error && <p className="bad">Could not load teams: {teams.error.message}</p>}
      <div className="row">
        <label>Team{' '}
          <select value={teamChoice} disabled={!canManage || teams.isLoading || !!teams.error}
            onChange={(e) => setTeamChoice(e.target.value)}>
            <option value="">No team</option>
            {teamChoice && !teams.data?.some((team) => String(team.id) === teamChoice) &&
              <option value={teamChoice}>Current team (unavailable)</option>}
            {teams.data?.map((team) => <option key={team.id} value={team.id}>{team.name}</option>)}
          </select>
        </label>
        {canManage && <button disabled={assignTeam.isPending || createTeam.isPending || teams.isLoading || !!teams.error}
          onClick={() => { setTeamNotice(''); assignTeam.mutate() }}>Save team</button>}
      </div>
      {canManage && !project.teamId && (
        <div className="row">
          <input aria-label="New team name" placeholder="New team name" value={newTeamName} maxLength={255}
            onChange={(e) => setNewTeamName(e.target.value)} />
          <button disabled={!newTeamName.trim() || createTeam.isPending || assignTeam.isPending}
            onClick={() => { setTeamNotice(''); createTeam.mutate() }}>Create and link team</button>
        </div>
      )}
      {teamNotice && <p role="status">{teamNotice}</p>}

      <h3>Members</h3>
      <p>Only project members can be assigned manual tasks. GitHub collaborators can also be added by importing the repository.</p>
      {members.error && <p className="bad">Could not load members: {members.error.message}</p>}
      {isAdmin && (
        <>
          <form className="row" onSubmit={(event) => {
            event.preventDefault()
            if (memberId) { setMemberNotice(''); addMember.mutate(Number(memberId)) }
          }}>
            <label>Add an app user{' '}
              <select value={memberId} onChange={(event) => setMemberId(event.target.value)}
                disabled={appUsers.isLoading || !!appUsers.error || members.isLoading || !!members.error || addMember.isPending}>
                <option value="">Select a user</option>
                {availableUsers.map((user) => <option key={user.id} value={user.id}>{user.name ? `${user.name} (${user.login})` : user.login}</option>)}
              </select>
            </label>
            <button disabled={!memberId || addMember.isPending || !!members.error}>Add to project</button>
          </form>
          <p className="muted">Users must sign in to the app first. Adding them here gives project access, not GitHub repository access.</p>
          {appUsers.error && <p className="bad">Could not load app users: {appUsers.error.message}</p>}
          {memberNotice && <p role="status" className={addMember.isError ? 'bad' : 'ok'}>{memberNotice}</p>}
        </>
      )}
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
      {reviews.error && <p className="bad">Could not load reviews: {reviews.error.message}</p>}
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
      ) : reviews.data && <p className="no">No reviews yet.</p>}

      <h3>Activity</h3>
      {activity.error && <p className="bad">Could not load activity: {activity.error.message}</p>}
      {activity.data?.length ? (
        <ul className="feed">
          {activity.data.map((a) => (
            <li key={a.id}>
              <small>{new Date(a.createdAt).toLocaleString()}</small> <strong>{a.actor ?? 'system'}</strong> {a.summary}
            </li>
          ))}
        </ul>
      ) : activity.data && <p className="no">No activity yet.</p>}
    </section>
  )
}
