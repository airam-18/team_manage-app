import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, type Me } from '../api'

const ROLES: Me['role'][] = ['ADMIN', 'TEAM_LEAD', 'DEVELOPER', 'CODE_REVIEWER']

export default function AdminView({ me }: { me: Me }) {
  const qc = useQueryClient()
  const users = useQuery({ queryKey: ['users'], queryFn: () => api.get<Me[]>('/api/users') })
  const setRole = useMutation({
    mutationFn: ({ id, role }: { id: number; role: string }) => api.put(`/api/users/${id}/role`, { role }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['users'] }),
    onError: (e: Error) => alert(e.message),
  })

  if (users.isLoading) return <p>Loading…</p>
  if (users.error) return <p className="bad">Could not load users: {users.error.message}</p>
  return (
    <>
      <table>
        <thead><tr><th>User</th><th>Role</th></tr></thead>
        <tbody>
          {users.data?.map((u) => (
            <tr key={u.id}>
              <td>{u.login}</td>
              <td>
                <select value={u.role} disabled={u.id === me.id}
                  onChange={(e) => setRole.mutate({ id: u.id, role: e.target.value })}>
                  {ROLES.map((r) => <option key={r}>{r}</option>)}
                </select>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      <p className="no">Role changes take effect the next time that user signs in.</p>
    </>
  )
}
