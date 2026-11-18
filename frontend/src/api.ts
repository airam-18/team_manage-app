export interface ProjectView {
  id: number
  name: string | null
  githubRepo: string | null
  connected: boolean
}

export interface TaskView {
  id: number
  title: string | null
  status: string | null
  pullRequestUrl: string | null
  reviewRequested: boolean
  reviewer: string | null
}

export interface Overview {
  projects: ProjectView[]
  tasks: TaskView[]
}

export async function fetchOverview(): Promise<Overview> {
  const res = await fetch('/api/github/overview')
  if (!res.ok) throw new Error(`Request failed: ${res.status}`)
  return res.json()
}

export async function post(path: string, body: unknown): Promise<void> {
  const res = await fetch(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
  if (!res.ok) throw new Error(`Request failed: ${res.status}`)
}
