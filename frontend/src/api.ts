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

export interface TaskItem {
  id: number
  projectId: number | null
  kind: string | null
  githubNumber: number | null
  title: string | null
  status: string | null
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

export class ApiError extends Error {
  status: number
  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

function csrfToken(): string {
  const match = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]+)/)
  return match ? decodeURIComponent(match[1]) : ''
}

async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = {}
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (method !== 'GET') headers['X-XSRF-TOKEN'] = csrfToken()
  const res = await fetch(path, {
    method,
    headers,
    credentials: 'same-origin',
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  if (!res.ok) {
    let message = `Request failed: ${res.status}`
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
}

export const LOGIN_URL = '/oauth2/authorization/github'

export async function logout() {
  const headers = { 'X-XSRF-TOKEN': csrfToken() }
  await fetch('/logout', { method: 'POST', headers, credentials: 'same-origin' })
  window.location.reload()
}

export function safeUrl(url: string | null | undefined) {
  return url && /^https?:\/\//i.test(url) ? url : undefined
}
