// Toutes les requêtes passent par l'API Gateway (point d'entrée unique).
export const API_URL: string = import.meta.env.VITE_API_URL ?? 'http://localhost:8888'

export type Session = {
  token: string
  username: string
  role: 'PATIENT' | 'MEDECIN' | 'ADMIN'
  nom: string
  patientId: string | null
}

const CLE = 'smart-healthcare-session'

export function chargerSession(): Session | null {
  try {
    const brut = sessionStorage.getItem(CLE)
    return brut ? (JSON.parse(brut) as Session) : null
  } catch {
    return null
  }
}

export function enregistrerSession(s: Session | null) {
  try {
    if (s) sessionStorage.setItem(CLE, JSON.stringify(s))
    else sessionStorage.removeItem(CLE)
  } catch {
    /* stockage indisponible : la session reste en mémoire */
  }
}

let sessionCourante: Session | null = chargerSession()
let surExpiration: () => void = () => {}

export function definirSession(s: Session | null) {
  sessionCourante = s
  enregistrerSession(s)
}

export function surSessionExpiree(cb: () => void) {
  surExpiration = cb
}

export class ApiError extends Error {
  constructor(public status: number, message: string) {
    super(message)
  }
}

async function lireErreur(res: Response): Promise<string> {
  const texte = await res.text()
  try {
    const json = JSON.parse(texte)
    return json.detail ?? json.erreur ?? json.message ?? json.title ?? texte
  } catch {
    return texte || res.statusText
  }
}

export async function api<T>(chemin: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers)
  if (sessionCourante) headers.set('Authorization', `Bearer ${sessionCourante.token}`)
  if (options.body && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json')
  const res = await fetch(API_URL + chemin, { ...options, headers })
  if (res.status === 401 && sessionCourante) surExpiration()
  if (!res.ok) throw new ApiError(res.status, `${res.status} - ${await lireErreur(res)}`)
  if (res.status === 204) return undefined as T
  const type = res.headers.get('Content-Type') ?? ''
  return (type.includes('json') ? await res.json() : await res.text()) as T
}

export async function login(username: string, password: string): Promise<Session> {
  const s = await api<Session>('/auth/login', { method: 'POST', body: JSON.stringify({ username, password }) })
  definirSession(s)
  return s
}

export type GraphQlReponse<T> = { data?: T; errors?: { message: string; path?: string[]; extensions?: Record<string, unknown> }[] }

export function graphql<T>(query: string, variables: Record<string, unknown> = {}) {
  return api<GraphQlReponse<T>>('/graphql', { method: 'POST', body: JSON.stringify({ query, variables }) })
}

export function soap(enveloppe: string) {
  return fetch(API_URL + '/ws', {
    method: 'POST',
    headers: {
      'Content-Type': 'text/xml; charset=utf-8',
      Authorization: `Bearer ${sessionCourante?.token ?? ''}`,
    },
    body: enveloppe,
  }).then(async (r) => ({ status: r.status, texte: await r.text() }))
}

export function dateFr(iso?: string | null) {
  if (!iso) return '—'
  const d = new Date(iso)
  return isNaN(d.getTime()) ? iso : d.toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'short' })
}
