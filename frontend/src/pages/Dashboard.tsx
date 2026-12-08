import { useCallback, useEffect, useState } from 'react'
import { dateFr, graphql, type GraphQlReponse } from '../api'
import { champIndisponible, couverture, dateFinValidite, humaniser, priorite, priseEnCharge, risque, typeAlerte, typesAlerte } from '../libelles'
import { useTechnique } from '../technique'

type Fiche = { id: string; typeAlerte: string; priorite: string; statutAdministratif: string; statutPriseEnCharge: string; interventionId: string | null; horodatage: string; workflowId: string | null }
type Dossier = {
  patientId: string
  nomComplet: string | null
  serviceHospitalier: string
  pathologie: string
  niveauRisque: string
  medecinReferent: string
  dernieresConstantes: { frequenceCardiaque: number; saturationOxygene: number; temperature: number; tensionSystolique: number; frequenceRespiratoire: number; chuteDetectee: boolean; horodatage: string } | null
  alertesRecentes: { id: string; types: string[]; priorite: string; scoreRisque: number; horodatage: string }[] | null
  traitementEnCours: string[] | null
  couverture: { statut: string; regime: string | null; dateFinValidite: string | null; groupeSanguin: string | null; allergies: string[] } | null
  interventions: Fiche[]
}
type Indicateurs = { patientsSuivis: number; interventionsTotal: number; interventionsAmbulance: number; interventionsNonCouvertes: number; alertesCritiquesRecentes: number | null; patientsParNiveauRisque: { niveau: string; nombre: number }[] }

const REQUETE_LISTE = `query Liste($service: String, $niveau: NiveauRisque) {
  filtrerPatients(serviceHospitalier: $service, niveauRisque: $niveau) {
    patientId nomComplet serviceHospitalier pathologie niveauRisque
  }
  indicateurs {
    patientsSuivis interventionsTotal interventionsAmbulance interventionsNonCouvertes alertesCritiquesRecentes
    patientsParNiveauRisque { niveau nombre }
  }
}`

const REQUETE_DOSSIER = `query Dossier($id: ID!) {
  patientDashboard(patientId: $id) {
    patientId nomComplet serviceHospitalier pathologie niveauRisque medecinReferent
    dernieresConstantes { frequenceCardiaque saturationOxygene temperature tensionSystolique frequenceRespiratoire chuteDetectee horodatage }
    alertesRecentes(limite: 5) { id types priorite scoreRisque horodatage }
    traitementEnCours
    couverture { statut regime dateFinValidite groupeSanguin allergies }
    interventions { id typeAlerte priorite statutAdministratif statutPriseEnCharge interventionId horodatage workflowId }
  }
}`

export default function Dashboard() {
  const technique = useTechnique()
  const [service, setService] = useState('')
  const [niveau, setNiveau] = useState('')
  const [liste, setListe] = useState<Dossier[]>([])
  const [indicateurs, setIndicateurs] = useState<Indicateurs | null>(null)
  const [selection, setSelection] = useState<string | null>('P001')
  const [dossier, setDossier] = useState<Dossier | null>(null)
  const [erreurs, setErreurs] = useState<GraphQlReponse<unknown>['errors']>([])
  const [voirRequete, setVoirRequete] = useState(false)

  const chargerListe = useCallback(async () => {
    try {
      const r = await graphql<{ filtrerPatients: Dossier[]; indicateurs: Indicateurs }>(REQUETE_LISTE, {
        service: service || null,
        niveau: niveau || null,
      })
      setListe(r.data?.filtrerPatients ?? [])
      setIndicateurs(r.data?.indicateurs ?? null)
    } catch (e) {
      setErreurs([{ message: (e as Error).message }])
    }
  }, [service, niveau])

  const chargerDossier = useCallback(async () => {
    if (!selection) return
    try {
      const r = await graphql<{ patientDashboard: Dossier }>(REQUETE_DOSSIER, { id: selection })
      setDossier(r.data?.patientDashboard ?? null)
      setErreurs(r.errors ?? [])
    } catch (e) {
      setErreurs([{ message: (e as Error).message }])
    }
  }, [selection])

  useEffect(() => {
    chargerListe()
  }, [chargerListe])

  useEffect(() => {
    chargerDossier()
    const t = setInterval(() => {
      chargerDossier()
      chargerListe()
    }, 5000)
    return () => clearInterval(t)
  }, [chargerDossier, chargerListe])

  const c = dossier?.dernieresConstantes

  return (
    <div className="page">
      <div className="titre-page">
        <h1>Suivi des patients</h1>
        {technique && <span className="badge proto-graphql">GraphQL · 1 requête = REST + SOAP + gRPC</span>}
        {technique && (
          <button className="secondaire" onClick={() => setVoirRequete(!voirRequete)}>
            {voirRequete ? 'Masquer' : 'Voir'} la requête GraphQL
          </button>
        )}
      </div>
      <p className="discret">
        Vue d’ensemble du service : constantes en direct, couverture sociale, traitement, alertes et interventions d’urgence de chaque patient.
      </p>
      {technique && voirRequete && <pre className="code">{REQUETE_DOSSIER}</pre>}

      {indicateurs && (
        <div className="kpis">
          <div className="kpi"><span>{indicateurs.patientsSuivis}</span>patients suivis</div>
          <div className="kpi"><span>{indicateurs.alertesCritiquesRecentes ?? '—'}</span>alertes critiques récentes</div>
          <div className="kpi"><span>{indicateurs.interventionsTotal}</span>interventions d'urgence</div>
          <div className="kpi"><span>{indicateurs.interventionsAmbulance}</span>ambulances envoyées</div>
          <div className="kpi"><span>{indicateurs.interventionsNonCouvertes}</span>patients non couverts pris en charge</div>
        </div>
      )}

      {erreurs && erreurs.length > 0 && (
        <div className="avertissement">
          <strong>{technique ? 'Réponse partielle :' : 'Informations momentanément indisponibles :'}</strong>
          {erreurs.map((e, i) => (
            <div key={i}>
              {technique
                ? `${e.path ? `[${e.path.join('.')}] ` : ''}${e.message}`
                : `${champIndisponible(e.path)[0].toUpperCase()}${champIndisponible(e.path).slice(1)} ne peut pas être affiché pour le moment. Le reste du dossier reste consultable.`}
            </div>
          ))}
        </div>
      )}

      <div className="grille large-gauche">
        <section className="carte">
          <h2>Patients</h2>
          <div className="filtres">
            <select value={service} onChange={(e) => setService(e.target.value)}>
              <option value="">Tous les services</option>
              {['Cardiologie', 'Endocrinologie', 'Pneumologie'].map((s) => <option key={s}>{s}</option>)}
            </select>
            <select value={niveau} onChange={(e) => setNiveau(e.target.value)}>
              <option value="">Tous les niveaux de risque</option>
              {['FAIBLE', 'MODERE', 'ELEVE', 'CRITIQUE'].map((n) => <option key={n} value={n}>{risque(n)}</option>)}
            </select>
          </div>
          {liste.map((p) => (
            <button key={p.patientId} className={`patient ${selection === p.patientId ? 'actif' : ''}`} onClick={() => setSelection(p.patientId)}>
              <div>
                <strong>{p.nomComplet ?? p.patientId}</strong>
                <small>{p.serviceHospitalier} · {p.pathologie}</small>
              </div>
              <span className={`pastille risque-${p.niveauRisque.toLowerCase()}`}>{technique ? p.niveauRisque : risque(p.niveauRisque)}</span>
            </button>
          ))}
        </section>

        {dossier && (
          <section className="carte">
            <div className="titre-section">
              <h2>{dossier.nomComplet ?? dossier.patientId} <small>({dossier.patientId})</small></h2>
              <span className={`pastille risque-${dossier.niveauRisque.toLowerCase()}`}>Risque {technique ? dossier.niveauRisque : risque(dossier.niveauRisque).toLowerCase()}</span>
            </div>
            <p className="discret">{dossier.serviceHospitalier} · {dossier.pathologie} · référent {dossier.medecinReferent}</p>

            <h3>Dernières constantes {technique && <span className="badge proto-grpc">gRPC</span>}</h3>
            {c ? (
              <div className="constantes">
                <div><span>{c.frequenceCardiaque}</span>bpm</div>
                <div><span>{c.saturationOxygene}%</span>{technique ? 'SpO2' : 'oxygène (SpO2)'}</div>
                <div><span>{c.temperature.toFixed(1)}°</span>temp.</div>
                <div><span>{c.tensionSystolique}</span>{technique ? 'PAS mmHg' : 'tension (mmHg)'}</div>
                <div><span>{c.frequenceRespiratoire}</span>{technique ? 'FR /min' : 'respirations /min'}</div>
                <div><span>{c.chuteDetectee ? 'OUI' : 'non'}</span>chute</div>
              </div>
            ) : (
              <p className="discret">Aucune mesure reçue pour ce patient (lancez une simulation dans « Surveillance et alertes »).</p>
            )}

            <div className="grille">
              <div>
                <h3>Couverture sociale {technique && <span className="badge proto-soap">SOAP</span>}</h3>
                {dossier.couverture ? (
                  <dl>
                    <dt>Statut</dt><dd><span className={`pastille ${dossier.couverture.statut === 'COUVERT' ? 'vert' : 'rouge'}`}>{technique ? dossier.couverture.statut : couverture(dossier.couverture.statut)}</span></dd>
                    <dt>Régime</dt><dd>{technique ? dossier.couverture.regime ?? '—' : humaniser(dossier.couverture.regime)}</dd>
                    <dt>Droits valables jusqu’au</dt><dd>{dateFinValidite(dossier.couverture.dateFinValidite)}</dd>
                    <dt>Groupe sanguin</dt><dd>{dossier.couverture.groupeSanguin ?? '—'}</dd>
                    <dt>Allergies</dt><dd>{dossier.couverture.allergies.join(', ') || 'aucune'}</dd>
                  </dl>
                ) : <p className="discret">Indisponible</p>}
              </div>
              <div>
                <h3>Traitement en cours {technique && <span className="badge proto-rest">REST</span>}</h3>
                {dossier.traitementEnCours ? (
                  <ul>{dossier.traitementEnCours.map((t) => <li key={t}>{t}</li>)}</ul>
                ) : <p className="discret">Indisponible</p>}
              </div>
            </div>

            <h3>Alertes récentes {technique && <span className="badge proto-grpc">gRPC</span>}</h3>
            {(dossier.alertesRecentes ?? []).length === 0 && <p className="discret">Aucune alerte.</p>}
            {(dossier.alertesRecentes ?? []).map((a) => (
              <div key={a.id} className="ligne">
                <span>{dateFr(a.horodatage)} · {technique ? a.types.join(', ') : typesAlerte(a.types)} · {technique ? 'score' : 'indice de gravité'} {a.scoreRisque}</span>
                <span className={`pastille prio-${a.priorite.toLowerCase()}`}>{technique ? a.priorite : priorite(a.priorite)}</span>
              </div>
            ))}

            <h3>{technique ? 'Fiches d’intervention d’urgence' : 'Interventions d’urgence'} {technique && <span className="badge proto-orchestration">Orchestrateur</span>}</h3>
            {dossier.interventions.length === 0 && <p className="discret">Aucune intervention d’urgence.</p>}
            {dossier.interventions.map((f) => (
              <div key={f.id} className="ligne">
                <div>
                  <strong>{technique ? f.typeAlerte : typeAlerte(f.typeAlerte)}</strong> · {dateFr(f.horodatage)}
                  {technique && <div className="discret">{f.id} · intervention {f.interventionId ?? 'non déclenchée'} · {f.workflowId}</div>}
                </div>
                <div className="actions">
                  <span className={`pastille prio-${f.priorite.toLowerCase()}`}>{technique ? f.priorite : priorite(f.priorite)}</span>
                  <span className={`pastille ${f.statutAdministratif === 'COUVERT' ? 'vert' : f.statutAdministratif === 'NON_COUVERT' ? 'rouge' : 'gris'}`}>{technique ? f.statutAdministratif : couverture(f.statutAdministratif)}</span>
                  <span className="pastille bleu">{technique ? f.statutPriseEnCharge : priseEnCharge(f.statutPriseEnCharge)}</span>
                </div>
              </div>
            ))}
          </section>
        )}
      </div>
    </div>
  )
}
