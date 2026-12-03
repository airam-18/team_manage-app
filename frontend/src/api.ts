export interface Me {
  id: number
  login: string
  name: string | null
  email: string | null
  avatarUrl: string | null
  role: 'ADMIN' | 'TEAM_LEAD' | 'DEVELOPER' | 'CODE_REVIEWER'
}

export interface Project {
  id: number
  name: string | null
  githubRepo: string | null
}

export interface ProjectDetails extends Project {
  description?: string | null
  ownerLogin?: string | null
  teamId?: number | null
  startDate?: string | null
  dueDate?: string | null
}

export interface ProjectMemberInfo {
  id: number
  login: string
  avatarUrl: string | null
  projectRole: Me['role']
}

export interface ActivityEvent {
  id: number
  actor: string | null
  type: string
  summary: string
  createdAt: string
}

export interface ReviewRecord {
  id: number
  taskId: number
  requestedBy: string | null
  reviewer: string | null
  state: string
  comment: string | null
  requestedAt: string
  decidedAt: string | null
}

export interface Team {
  id: number
  name: string
  description: string | null
  leadLogin: string | null
  members: string[]
}

export interface TaskItem {
  id: number
  projectId: number | null
  kind: string | null
  githubNumber: number | null
  title: string | null
  status: string | null
  priority: string | null
  githubUrl: string | null
  assigneeLogin: string | null
  reviewer: string | null
  deadline: string | null
  overdue: boolean
}

export interface Progress {
  projectId: number
  name: string | null
  githubRepo: string | null
  total: number
  byStatus: Record<string, number>
  percentDone: number
  openPullRequests: number
  overdue: number
}

export interface MemberStatus {
  login: string
  avatarUrl: string | null
  appRole: string | null
  inProgress: number
  todo: number
  pendingReviews: number
  currentWork: TaskItem[]
}

export interface MyTasks {
  assigned: TaskItem[]
  reviewsRequested: TaskItem[]
}

export interface Message {
  id: number
  senderLogin: string
  recipientLogin: string | null
  projectId: number | null
  body: string
  createdAt: string
  readAt: string | null
}

export interface MessageContact {
  login: string
  name: string | null
  registered: boolean
}

export class ApiError extends Error {
  status: number
  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = {}
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (method !== 'GET') {
    const csrf = await request<{ token: string }>('GET', '/api/csrf')
    headers['X-XSRF-TOKEN'] = csrf.token
  }
  let res: Response
  try {
    res = await fetch(path, {
      method,
      headers,
      credentials: 'same-origin',
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    throw new Error('Cannot reach the server. Make sure the frontend and backend are running, then try again.')
  }
  if (!res.ok) {
    let message = res.status === 502 || res.status === 503 || res.status === 504
      ? 'The backend is unavailable. Start it and try again.'
      : `Request failed: ${res.status}`
    try {
      const data = await res.json()
      if (data?.message) message = data.message
    } catch {
      // keep default message
    }
    throw new ApiError(res.status, message)
  }
  const text = await res.text()
  return (text ? JSON.parse(text) : undefined) as T
}

export const api = {
  get: <T,>(path: string) => request<T>('GET', path),
  post: <T,>(path: string, body: unknown = {}) => request<T>('POST', path, body),
  put: <T,>(path: string, body: unknown) => request<T>('PUT', path, body),
  del: <T,>(path: string) => request<T>('DELETE', path),
}

export const LOGIN_URL = '/oauth2/authorization/github'

export async function logout() {
  await request<void>('POST', '/logout')
  window.location.reload()
}

export function safeUrl(url: string | null | undefined) {
  return url && /^https?:\/\//i.test(url) ? url : undefined
}
