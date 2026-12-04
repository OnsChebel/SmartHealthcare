import { useCallback, useEffect, useState } from 'react'
import { api, dateFr } from '../api'

type Alerte = { alerteId: string; patientId: string; types: string[]; priorite: string; scoreRisque: number; description: string; horodatage: string }
type Stats = { mesuresRecues: number; mesuresRejetees: number; alertesEmises: number; alertesDoublonsSupprimees: number; alertesParPriorite: Record<string, number>; patientsSurveilles: number; abonnesTempsReel: number }
type Resultat = { patientId: string; scenario: string; mesuresEnvoyees: number; mesuresValides: number; mesuresRejetees: number; alertes: Alerte[]; erreurs: string[] }

const SCENARIOS = [
  { id: 'NORMAL', libelle: 'Constantes normales', classe: 'secondaire' },
  { id: 'CRITIQUE', libelle: 'Détresse cardio-respiratoire', classe: 'danger' },
  { id: 'CHUTE', libelle: 'Chute détectée', classe: 'danger' },
  { id: 'INVALIDE', libelle: 'Données invalides', classe: 'secondaire' },
]

export default function Alertes() {
  const [alertes, setAlertes] = useState<Alerte[]>([])
  const [stats, setStats] = useState<Stats | null>(null)
  const [patient, setPatient] = useState('P001')
  const [resultat, setResultat] = useState<Resultat | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)
  const [enCours, setEnCours] = useState(false)

  const charger = useCallback(async () => {
    try {
      const [a, s] = await Promise.all([api<Alerte[]>('/api/telemetrie/alertes?limite=15'), api<Stats>('/api/telemetrie/statistiques')])
      setAlertes(a)
      setStats(s)
      setErreur(null)
    } catch (e) {
      setErreur((e as Error).message)
    }
  }, [])

  useEffect(() => {
    charger()
    const t = setInterval(charger, 3000) // rafraîchissement quasi temps réel
    return () => clearInterval(t)
  }, [charger])

  async function simuler(scenario: string) {
    setEnCours(true)
    setResultat(null)
    try {
      setResultat(await api<Resultat>('/api/telemetrie/simulation', {
        method: 'POST',
        body: JSON.stringify({ patientId: patient, scenario, nombre: 5 }),
      }))
      await charger()
    } catch (e) {
      setErreur((e as Error).message)
    } finally {
      setEnCours(false)
    }
  }

  return (
    <div className="page">
      <div className="titre-page">
        <h1>Télémétrie & alertes temps réel</h1>
        <span className="badge proto-grpc">gRPC · streaming bidirectionnel + serveur</span>
      </div>
      {erreur && <p className="erreur">{erreur}</p>}

      {stats && (
        <div className="kpis">
          <div className="kpi"><span>{stats.mesuresRecues}</span>mesures reçues</div>
          <div className="kpi"><span>{stats.mesuresRejetees}</span>mesures rejetées</div>
          <div className="kpi"><span>{stats.alertesEmises}</span>alertes émises</div>
          <div className="kpi"><span>{stats.alertesDoublonsSupprimees}</span>doublons supprimés</div>
          <div className="kpi"><span>{stats.abonnesTempsReel}</span>abonnés gRPC</div>
        </div>
      )}

      <section className="carte">
        <h2>Capteur IoT virtuel</h2>
        <p className="discret">
          Envoie 5 mesures via un flux gRPC bidirectionnel (même chemin que le simulateur en ligne de commande). Les alertes
          HAUTE/CRITIQUE sont poussées à l'orchestrateur qui lance le workflow d'urgence.
        </p>
        <div className="actions">
          <select value={patient} onChange={(e) => setPatient(e.target.value)}>
            {['P001', 'P002', 'P003', 'P004'].map((p) => <option key={p}>{p}</option>)}
          </select>
          {SCENARIOS.map((s) => (
            <button key={s.id} className={s.classe} disabled={enCours} onClick={() => simuler(s.id)}>
              {s.libelle}
            </button>
          ))}
        </div>
        {resultat && (
          <div className="resultat">
            <strong>{resultat.scenario}</strong> sur {resultat.patientId} : {resultat.mesuresEnvoyees} envoyées, {resultat.mesuresValides} valides,{' '}
            {resultat.mesuresRejetees} rejetées, {resultat.alertes.length} alerte(s).
            {resultat.erreurs.length > 0 && <ul>{[...new Set(resultat.erreurs)].map((e) => <li key={e}>{e}</li>)}</ul>}
          </div>
        )}
      </section>

      <section className="carte">
        <h2>Flux d'alertes (priorisées)</h2>
        {alertes.length === 0 && <p className="discret">Aucune alerte pour le moment.</p>}
        {alertes.map((a) => (
          <div key={a.alerteId} className={`ligne alerte prio-bord-${a.priorite.toLowerCase()}`}>
            <div>
              <strong>{a.patientId}</strong> · {a.types.join(', ')} · {dateFr(a.horodatage)}
              <div className="discret">{a.description}</div>
            </div>
            <div className="actions">
              <span className="score">score {a.scoreRisque}</span>
              <span className={`pastille prio-${a.priorite.toLowerCase()}`}>{a.priorite}</span>
            </div>
          </div>
        ))}
      </section>
    </div>
  )
}
