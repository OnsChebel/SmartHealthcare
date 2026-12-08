import { useCallback, useEffect, useState } from 'react'
import { api, dateFr } from '../api'
import { couverture, duree, etape, messageEtape, messageUtilisateur, priorite, sourceAlerte, statutEtape, statutUrgence, typesAlerte } from '../libelles'
import { useTechnique } from '../technique'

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
  const technique = useTechnique()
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
      setErreur(technique ? (e as Error).message : messageUtilisateur(e))
    }
  }, [technique])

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
      setErreur(technique ? (e as Error).message : messageUtilisateur(e))
    }
  }

  return (
    <div className="page">
      <div className="titre-page">
        <h1>Prise en charge des urgences</h1>
        {technique && <span className="badge proto-orchestration">gRPC → SOAP → REST → SOAP → GraphQL</span>}
      </div>
      <p className="discret">
        Chaque alerte critique déclenche automatiquement la même chaîne : dossier du patient, droits d’assurance, ambulance, facturation
        et fiche transmise au médecin. <strong>L’urgence passe toujours avant l’administratif.</strong>
      </p>
      {erreur && <p className="erreur">{erreur}</p>}

      <section className="carte">
        <h2>Signaler une urgence</h2>
        <p className="discret">À utiliser lorsque l’alerte ne vient pas d’un capteur. La prise en charge est identique à celle d’une alerte automatique.</p>
        <div className="actions">
          <select value={patient} onChange={(e) => setPatient(e.target.value)} aria-label="Patient concerné">
            {['P001', 'P002', 'P003', 'P004'].map((p) => <option key={p}>{p}</option>)}
          </select>
          <button className="danger" onClick={declarer}>Signaler une baisse critique du taux d’oxygène</button>
        </div>
      </section>

      {workflows.length === 0 && <p className="discret">Aucune urgence prise en charge pour le moment.</p>}
      {workflows.map((w) => (
        <section key={w.id} className="carte">
          <button className="entete-workflow" onClick={() => setOuvert(ouvert === w.id ? null : w.id)}>
            <div>
              <strong>{w.nomPatient ?? w.alerte.patientId}</strong> ({w.alerte.patientId}) · {typesAlerte(w.alerte.types)}
              <div className="discret">
                {dateFr(w.debut)} · {sourceAlerte(w.alerte.source)}
                {technique
                  ? ` · ${w.id} · durée ${w.dureeTotaleMs ?? '…'} ms · latence alerte → fin ${w.latenceAlerteMs ?? '…'} ms`
                  : ` · prise en charge en ${duree(w.dureeTotaleMs)}`}
              </div>
            </div>
            <div className="actions">
              <span className={`pastille prio-${w.alerte.priorite.toLowerCase()}`}>{priorite(w.alerte.priorite)}</span>
              <span className={`pastille ${w.statutAdministratif === 'COUVERT' ? 'vert' : w.statutAdministratif === 'NON_COUVERT' ? 'rouge' : 'gris'}`}>
                {technique ? w.statutAdministratif : couverture(w.statutAdministratif)}
              </span>
              <span className={`pastille ${w.statut === 'TERMINE' ? 'vert' : 'orange'}`}>{technique ? w.statut : statutUrgence(w.statut)}</span>
            </div>
          </button>
          {ouvert === w.id && (
            <ol className="timeline">
              {w.etapes.map((e) => (
                <li key={e.ordre} className={`etape etape-${e.statut.toLowerCase()}`}>
                  <div className="etape-titre">
                    {technique && <span className={`badge proto-${e.protocole.split(' ')[0].toLowerCase()}`}>{e.protocole}</span>}
                    <strong>{e.ordre}. {technique ? e.nom : etape(e.nom)}</strong>
                    <span className="statut-etape">{technique ? e.statut : statutEtape(e.statut)}</span>
                    {technique && <small>{e.dureeMs} ms</small>}
                  </div>
                  <p>{technique ? e.message : messageEtape(e.nom, e.statut, e.message)}</p>
                </li>
              ))}
            </ol>
          )}
        </section>
      ))}
    </div>
  )
}
