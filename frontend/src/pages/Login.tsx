import { useState, type FormEvent } from 'react'
import { login, type Session } from '../api'

const COMPTES = [
  { u: 'sami', p: 'patient123', libelle: 'Patient (P001)' },
  { u: 'dr.benali', p: 'medecin123', libelle: 'Médecin (Dr Ben Ali)' },
  { u: 'admin', p: 'admin123', libelle: 'Administrateur' },
]

export default function Login({ onConnecte }: { onConnecte: (s: Session) => void }) {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [erreur, setErreur] = useState<string | null>(null)
  const [chargement, setChargement] = useState(false)

  async function soumettre(e: FormEvent) {
    e.preventDefault()
    setErreur(null)
    setChargement(true)
    try {
      onConnecte(await login(username, password))
    } catch (err) {
      setErreur(err instanceof Error ? err.message : String(err))
    } finally {
      setChargement(false)
    }
  }

  return (
    <div className="login">
      <form className="carte" onSubmit={soumettre}>
        <div className="marque grand">
          <span className="logo">✚</span>
          <div>
            <strong>Smart Healthcare</strong>
            <small>Suivi connecté des patients et prise en charge des urgences</small>
          </div>
        </div>
        <label>
          Identifiant
          <input value={username} onChange={(e) => setUsername(e.target.value)} autoFocus />
        </label>
        <label>
          Mot de passe
          <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} />
        </label>
        {erreur && <p className="erreur">{erreur}</p>}
        <button disabled={chargement || !username || !password}>{chargement ? 'Connexion…' : 'Se connecter'}</button>
        <p className="aide">Comptes de démonstration :</p>
        <div className="comptes">
          {COMPTES.map((c) => (
            <button
              type="button"
              key={c.u}
              className="secondaire"
              onClick={() => {
                setUsername(c.u)
                setPassword(c.p)
              }}
            >
              {c.libelle}
            </button>
          ))}
        </div>
      </form>
    </div>
  )
}
