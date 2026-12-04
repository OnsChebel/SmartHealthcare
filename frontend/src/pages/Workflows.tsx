import { useCallback, useEffect, useState } from 'react'
import { api, dateFr } from '../api'

type Etape = { ordre: number; nom: string; protocole: string; statut: 'OK' | 'DEGRADE' | 'ECHEC' | 'IGNOREE'; message: string; dureeMs: number; horodatage: string }
type Workflow = {
  id: string
  statut: string
  debut: string
  dureeTotaleMs: number | null
  latenceAlerteMs: number | null
  nomPatient: string | null
  statutAdministratif: string
  statutPriseEnCharge: string
  alerte: { alerteId: string; patientId: string; types: string[]; priorite: string; scoreRisque: number; source: string }
  etapes: Etape[]
}

export default function Workflows() {
  const [workflows, setWorkflows] = useState<Workflow[]>([])
  const [ouvert, setOuvert] = useState<string | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)
  const [patient, setPatient] = useState('P003')

  const charger = useCallback(async () => {
    try {
      const w = await api<Workflow[]>('/api/orchestrateur/workflows')
      setWorkflows(w)
      setOuvert((o) => o ?? w[0]?.id ?? null)
      setErreur(null)
    } catch (e) {
      setErreur((e as Error).message)
    }
  }, [])

  useEffect(() => {
    charger()
    const t = setInterval(charger, 3000)
    return () => clearInterval(t)
  }, [charger])

  async function declarer() {
    try {
      await api('/api/orchestrateur/alertes', {
        method: 'POST',
        body: JSON.stringify({ patientId: patient, priorite: 'CRITIQUE', typeAlerte: 'DESATURATION' }),
      })
      setTimeout(charger, 1500)
    } catch (e) {
      setErreur((e as Error).message)
    }
  }

  return (
    <div className="page">
      <div className="titre-page">
        <h1>Workflows d'urgence</h1>
        <span className="badge proto-orchestration">gRPC → SOAP → REST → SOAP → GraphQL</span>
      </div>
      {erreur && <p className="erreur">{erreur}</p>}

      <section className="carte">
        <h2>Déclarer une alerte manuellement</h2>
        <p className="discret">Même processus que pour une alerte reçue en gRPC (utile si aucun capteur n'est lancé).</p>
        <div className="actions">
          <select value={patient} onChange={(e) => setPatient(e.target.value)}>
            {['P001', 'P002', 'P003', 'P004'].map((p) => <option key={p}>{p}</option>)}
          </select>
          <button className="danger" onClick={declarer}>Déclarer une désaturation critique</button>
        </div>
      </section>

      {workflows.length === 0 && <p className="discret">Aucun workflow exécuté pour le moment.</p>}
      {workflows.map((w) => (
        <section key={w.id} className="carte">
          <button className="entete-workflow" onClick={() => setOuvert(ouvert === w.id ? null : w.id)}>
            <div>
              <strong>{w.id}</strong> · {w.alerte.patientId} {w.nomPatient ? `(${w.nomPatient})` : ''} · {w.alerte.types.join(', ')}
              <div className="discret">
                {dateFr(w.debut)} · source {w.alerte.source} · durée {w.dureeTotaleMs ?? '…'} ms · latence alerte → fin {w.latenceAlerteMs ?? '…'} ms
              </div>
            </div>
            <div className="actions">
              <span className={`pastille prio-${w.alerte.priorite.toLowerCase()}`}>{w.alerte.priorite}</span>
              <span className={`pastille ${w.statutAdministratif === 'COUVERT' ? 'vert' : w.statutAdministratif === 'NON_COUVERT' ? 'rouge' : 'gris'}`}>{w.statutAdministratif}</span>
              <span className={`pastille ${w.statut === 'TERMINE' ? 'vert' : 'orange'}`}>{w.statut}</span>
            </div>
          </button>
          {ouvert === w.id && (
            <ol className="timeline">
              {w.etapes.map((e) => (
                <li key={e.ordre} className={`etape etape-${e.statut.toLowerCase()}`}>
                  <div className="etape-titre">
                    <span className={`badge proto-${e.protocole.split(' ')[0].toLowerCase()}`}>{e.protocole}</span>
                    <strong>{e.ordre}. {e.nom}</strong>
                    <span className="statut-etape">{e.statut}</span>
                    <small>{e.dureeMs} ms</small>
                  </div>
                  <p>{e.message}</p>
                </li>
              ))}
            </ol>
          )}
        </section>
      ))}
    </div>
  )
}
