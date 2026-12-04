import { useEffect, useState } from 'react'
import { definirSession, chargerSession, surSessionExpiree, type Session } from './api'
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
  { id: 'dashboard', titre: 'Tableau de bord', protocole: 'GraphQL', roles: ['MEDECIN', 'ADMIN'] },
  { id: 'alertes', titre: 'Télémétrie & alertes', protocole: 'gRPC', roles: ['MEDECIN', 'ADMIN'] },
  { id: 'workflows', titre: "Workflows d'urgence", protocole: 'Orchestration', roles: ['MEDECIN', 'ADMIN'] },
  { id: 'sante', titre: 'État des services', protocole: 'Résilience', roles: ['MEDECIN', 'ADMIN'] },
  { id: 'soap', titre: 'Console SOAP', protocole: 'SOAP', roles: ['ADMIN'] },
]

export default function App() {
  const [session, setSession] = useState<Session | null>(chargerSession())
  const [onglet, setOnglet] = useState('portail')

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
    <div className="app">
      <header className="entete">
        <div className="marque">
          <span className="logo">✚</span>
          <div>
            <strong>Smart Healthcare</strong>
            <small>Hôpital connecté — données fictives</small>
          </div>
        </div>
        <nav>
          {visibles.map((o) => (
            <button key={o.id} className={onglet === o.id ? 'actif' : ''} onClick={() => setOnglet(o.id)}>
              {o.titre}
              <span className={`badge proto-${o.protocole.toLowerCase()}`}>{o.protocole}</span>
            </button>
          ))}
        </nav>
        <div className="utilisateur">
          <span>
            {session.nom} <em>{session.role}</em>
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
        Client Web unique → API Gateway (JWT) → SOAP · REST · GraphQL · gRPC · Orchestrateur. Prototype pédagogique, ce
        n'est pas un dispositif médical.
      </footer>
    </div>
  )
}
