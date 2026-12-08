import { useCallback, useEffect, useState } from 'react'
import { api, dateFr } from '../api'
import { messageUtilisateur, priorite, raisonRejet, typesAlerte } from '../libelles'
import { useTechnique } from '../technique'

type Alerte = { alerteId: string; patientId: string; types: string[]; priorite: string; scoreRisque: number; description: string; horodatage: string }
type Stats = { mesuresRecues: number; mesuresRejetees: number; alertesEmises: number; alertesDoublonsSupprimees: number; alertesParPriorite: Record<string, number>; patientsSurveilles: number; abonnesTempsReel: number }
type Resultat = { patientId: string; scenario: string; mesuresEnvoyees: number; mesuresValides: number; mesuresRejetees: number; alertes: Alerte[]; erreurs: string[] }

const SCENARIOS = [
  { id: 'NORMAL', libelle: 'Constantes normales', classe: 'secondaire', nom: 'Constantes normales' },
  { id: 'CRITIQUE', libelle: 'Détresse cardio-respiratoire', classe: 'danger', nom: 'Détresse cardio-respiratoire' },
  { id: 'CHUTE', libelle: 'Chute détectée', classe: 'danger', nom: 'Chute détectée' },
  { id: 'INVALIDE', libelle: 'Capteur défaillant', classe: 'secondaire', nom: 'Mesures incohérentes (capteur défaillant)' },
]

export default function Alertes() {
  const technique = useTechnique()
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
      setErreur(technique ? (e as Error).message : messageUtilisateur(e))
    }
  }, [technique])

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
      setErreur(technique ? (e as Error).message : messageUtilisateur(e))
    } finally {
      setEnCours(false)
    }
  }

  const scenarioResultat = resultat ? SCENARIOS.find((s) => s.id === resultat.scenario) : undefined

  return (
    <div className="page">
      <div className="titre-page">
        <h1>Surveillance et alertes en direct</h1>
        {technique && <span className="badge proto-grpc">gRPC · streaming bidirectionnel + serveur</span>}
      </div>
      <p className="discret">
        Les dispositifs de surveillance transmettent en continu les constantes des patients. Une alerte est créée dès qu’un seuil est
        dépassé, classée par gravité ; les alertes hautes et critiques déclenchent automatiquement la prise en charge d’urgence.
      </p>
      {erreur && <p className="erreur">{erreur}</p>}

      {stats && (
        <div className="kpis">
          <div className="kpi"><span>{stats.mesuresRecues}</span>mesures reçues</div>
          <div className="kpi"><span>{stats.mesuresRejetees}</span>mesures rejetées (incohérentes)</div>
          <div className="kpi"><span>{stats.alertesEmises}</span>alertes émises</div>
          <div className="kpi"><span>{stats.alertesDoublonsSupprimees}</span>alertes répétées ignorées</div>
          <div className="kpi"><span>{stats.abonnesTempsReel}</span>{technique ? 'abonnés gRPC' : 'poste(s) à l’écoute des alertes'}</div>
        </div>
      )}

      <section className="carte">
        <h2>{technique ? 'Capteur IoT virtuel' : 'Simulation d’un dispositif de surveillance'}</h2>
        <p className="discret">
          {technique
            ? 'Envoie 5 mesures via un flux gRPC bidirectionnel (même chemin que le simulateur en ligne de commande). Les alertes HAUTE/CRITIQUE sont poussées à l’orchestrateur qui lance le workflow d’urgence.'
            : 'Simule 5 mesures envoyées par le dispositif d’un patient, pour observer la détection d’une alerte et la prise en charge qui en découle.'}
        </p>
        <div className="actions">
          <select value={patient} onChange={(e) => setPatient(e.target.value)} aria-label="Patient surveillé">
            {['P001', 'P002', 'P003', 'P004'].map((p) => <option key={p}>{p}</option>)}
          </select>
          {SCENARIOS.map((s) => (
            <button key={s.id} className={s.classe} disabled={enCours} onClick={() => simuler(s.id)}>
              {technique ? (s.id === 'INVALIDE' ? 'Données invalides' : s.libelle) : s.libelle}
            </button>
          ))}
        </div>
        {resultat && (
          <div className="resultat">
            <strong>{technique ? resultat.scenario : scenarioResultat?.nom ?? resultat.scenario}</strong> · patient {resultat.patientId} :{' '}
            {resultat.mesuresEnvoyees} mesures envoyées, {resultat.mesuresValides} valides, {resultat.mesuresRejetees} rejetées,{' '}
            {resultat.alertes.length} alerte(s).
            {resultat.erreurs.length > 0 && (
              <>
                <div className="discret" style={{ marginTop: '0.4rem' }}>Mesures refusées, sans interruption de la surveillance :</div>
                <ul>{[...new Set(resultat.erreurs)].map((e) => <li key={e}>{technique ? e : raisonRejet(e)}</li>)}</ul>
              </>
            )}
          </div>
        )}
      </section>

      <section className="carte">
        <h2>Alertes en cours, par ordre de gravité</h2>
        {alertes.length === 0 && <p className="discret">Aucune alerte pour le moment.</p>}
        {alertes.map((a) => (
          <div key={a.alerteId} className={`ligne alerte prio-bord-${a.priorite.toLowerCase()}`}>
            <div>
              <strong>{a.patientId}</strong> · {technique ? a.types.join(', ') : typesAlerte(a.types)} · {dateFr(a.horodatage)}
              <div className="discret">{a.description}</div>
            </div>
            <div className="actions">
              <span className="score">{technique ? `score ${a.scoreRisque}` : `indice de gravité ${a.scoreRisque}`}</span>
              <span className={`pastille prio-${a.priorite.toLowerCase()}`}>{technique ? a.priorite : priorite(a.priorite)}</span>
            </div>
          </div>
        ))}
      </section>
    </div>
  )
}
