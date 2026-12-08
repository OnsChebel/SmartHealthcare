import { useEffect, useState } from 'react'
import { definirSession, chargerSession, surSessionExpiree, type Session } from './api'
import { FournisseurTechnique, useEtatTechnique } from './technique'
import Login from './pages/Login'
import PatientPortal from './pages/PatientPortal'
import Dashboard from './pages/Dashboard'
import Alertes from './pages/Alertes'
import Workflows from './pages/Workflows'
import Sante from './pages/Sante'
import SoapConsole from './pages/SoapConsole'

type Onglet = { id: string; titre: string; protocole: string; roles: Session['role'][] }

const ONGLETS: Onglet[] = [
  { id: 'portail', titre: 'Portail patient', protocole: 'REST', roles: ['PATIENT', 'MEDECIN', 'ADMIN'] },
  { id: 'dashboard', titre: 'Suivi des patients', protocole: 'GraphQL', roles: ['MEDECIN', 'ADMIN'] },
  { id: 'alertes', titre: 'Surveillance et alertes', protocole: 'gRPC', roles: ['MEDECIN', 'ADMIN'] },
  { id: 'workflows', titre: 'Urgences', protocole: 'Orchestration', roles: ['MEDECIN', 'ADMIN'] },
  { id: 'sante', titre: 'Disponibilité des services', protocole: 'Résilience', roles: ['MEDECIN', 'ADMIN'] },
  { id: 'soap', titre: 'Assurance maladie (admin)', protocole: 'SOAP', roles: ['ADMIN'] },
]

const ROLES: Record<Session['role'], string> = { PATIENT: 'Patient', MEDECIN: 'Médecin', ADMIN: 'Administrateur' }

export default function App() {
  const [session, setSession] = useState<Session | null>(chargerSession())
  const [onglet, setOnglet] = useState('portail')
  const [technique, setTechnique] = useEtatTechnique()

  useEffect(() => {
    surSessionExpiree(() => deconnecter())
  }, [])

  function connecte(s: Session) {
    setSession(s)
    setOnglet(s.role === 'PATIENT' ? 'portail' : 'dashboard')
  }

  function deconnecter() {
    definirSession(null)
    setSession(null)
  }

  if (!session) return <Login onConnecte={connecte} />

  const visibles = ONGLETS.filter((o) => o.roles.includes(session.role))

  return (
    <FournisseurTechnique valeur={technique}>
      <div className="app">
        <header className="entete">
          <div className="marque">
            <span className="logo">✚</span>
            <div>
              <strong>Smart Healthcare</strong>
              <small>Suivi connecté des patients</small>
            </div>
          </div>
          <nav>
            {visibles.map((o) => (
              <button key={o.id} className={onglet === o.id ? 'actif' : ''} onClick={() => setOnglet(o.id)}>
                {o.titre}
                {technique && <span className={`badge proto-${o.protocole.toLowerCase()}`}>{o.protocole}</span>}
              </button>
            ))}
          </nav>
          <div className="utilisateur">
            <span>
              {session.nom} <em>{ROLES[session.role]}</em>
            </span>
            <button className="secondaire" onClick={deconnecter}>
              Déconnexion
            </button>
          </div>
        </header>
        <main>
          {onglet === 'portail' && <PatientPortal session={session} />}
          {onglet === 'dashboard' && <Dashboard />}
          {onglet === 'alertes' && <Alertes />}
          {onglet === 'workflows' && <Workflows />}
          {onglet === 'sante' && <Sante />}
          {onglet === 'soap' && <SoapConsole />}
        </main>
        <footer>
          <span>
            {technique
              ? 'Client Web unique → API Gateway (JWT) → SOAP · REST · GraphQL · gRPC · Orchestrateur. Prototype pédagogique, ce n’est pas un dispositif médical.'
              : 'Prototype pédagogique : données fictives, ne constitue pas un dispositif médical.'}
          </span>
          {session.role !== 'PATIENT' && (
            <label className="bascule">
              <input type="checkbox" checked={technique} onChange={(e) => setTechnique(e.target.checked)} />
              Afficher les détails techniques (démonstration)
            </label>
          )}
        </footer>
      </div>
    </FournisseurTechnique>
  )
}
