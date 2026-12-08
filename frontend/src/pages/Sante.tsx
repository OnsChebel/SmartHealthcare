import { useCallback, useEffect, useState } from 'react'
import { api, dateFr } from '../api'
import { etatConnexion, service } from '../libelles'
import { useTechnique } from '../technique'

type Disjoncteur = { service: string; etat: 'FERME' | 'OUVERT' | 'SEMI_OUVERT'; echecsConsecutifs: number; ouvertJusqua: string | null; derniereErreur: string | null }
type Sante = {
  services: Record<string, 'UP' | 'DOWN'>
  disjoncteurs: Disjoncteur[]
  abonnementAlertesGrpc: { abonne: boolean; etatCanal: string; derniereAlerteRecue: string | null; derniereErreur: string | null }
  alertesEnAttente: number
  workflowsExecutes: number
}

export default function SantePage() {
  const technique = useTechnique()
  const [sante, setSante] = useState<Sante | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)

  const charger = useCallback(async () => {
    try {
      setSante(await api<Sante>('/api/orchestrateur/sante'))
      setErreur(null)
    } catch (e) {
      setErreur(technique ? `Orchestrateur injoignable : ${(e as Error).message}` : 'Impossible de vérifier la disponibilité des services pour le moment. Nouvelle tentative automatique.')
    }
  }, [technique])

  useEffect(() => {
    charger()
    const t = setInterval(charger, 3000)
    return () => clearInterval(t)
  }, [charger])

  const toutVa = sante ? Object.values(sante.services).every((e) => e === 'UP') : true

  return (
    <div className="page">
      <div className="titre-page">
        <h1>Disponibilité des services</h1>
        {technique && <span className="badge proto-résilience">timeout · retry · circuit breaker</span>}
      </div>
      <p className="discret">
        Cette page indique si les services de l’hôpital répondent. Si l’un d’eux est indisponible (par exemple l’assurance maladie),
        <strong> les urgences continuent d’être prises en charge</strong> : seule la vérification des droits et la facturation sont reportées.
      </p>
      {technique && (
        <p className="discret">
          Démonstration : <code>docker compose stop soap-insurance-service</code> puis déclenchez une alerte. Le workflow continue en
          mode dégradé et le disjoncteur SOAP s’ouvre après 3 échecs.
        </p>
      )}
      {erreur && <p className="erreur">{erreur}</p>}
      {sante && (
        <>
          <div className={toutVa ? 'bandeau bandeau-ok' : 'bandeau bandeau-alerte'}>
            {toutVa
              ? 'Tous les services répondent normalement.'
              : 'Un service est indisponible. Les urgences restent prises en charge, certaines vérifications sont reportées.'}
          </div>
          <div className="kpis">
            {Object.entries(sante.services).map(([nom, etat]) => (
              <div key={nom} className={`kpi ${etat === 'UP' ? 'kpi-ok' : 'kpi-ko'}`}>
                <span>{etat === 'UP' ? 'Opérationnel' : 'Indisponible'}</span>
                {service(nom)}
              </div>
            ))}
          </div>
          <section className="carte">
            <h2>{technique ? 'Disjoncteurs (circuit breakers) de l’orchestrateur' : 'Connexions entre les services'}</h2>
            {sante.disjoncteurs.map((d) => (
              <div key={d.service} className="ligne">
                <div>
                  <strong>{service(d.service)}</strong>
                  {d.echecsConsecutifs > 0 && (
                    <span className="discret"> · {d.echecsConsecutifs} tentative(s) échouée(s) d’affilée</span>
                  )}
                  {technique && d.derniereErreur && <div className="discret">{d.derniereErreur}</div>}
                </div>
                <span className={`pastille ${d.etat === 'FERME' ? 'vert' : d.etat === 'OUVERT' ? 'rouge' : 'orange'}`}>
                  {technique
                    ? `${d.etat}${d.ouvertJusqua ? ` jusqu'à ${dateFr(d.ouvertJusqua)}` : ''}`
                    : etatConnexion(d.etat, d.ouvertJusqua, dateFr)}
                </span>
              </div>
            ))}
          </section>
          <section className="carte">
            <h2>{technique ? 'Abonnement gRPC aux alertes' : 'Réception des alertes en direct'}</h2>
            <dl>
              <dt>{technique ? 'Abonné' : 'Connexion'}</dt>
              <dd>
                {sante.abonnementAlertesGrpc.abonne
                  ? 'Connecté'
                  : 'Reconnexion en cours (nouvel essai toutes les 5 secondes)'}
              </dd>
              {technique && <><dt>État du canal</dt><dd>{sante.abonnementAlertesGrpc.etatCanal}</dd></>}
              <dt>Dernière alerte reçue</dt><dd>{dateFr(sante.abonnementAlertesGrpc.derniereAlerteRecue)}</dd>
              <dt>Alertes en attente</dt><dd>{sante.alertesEnAttente}</dd>
              <dt>Urgences traitées</dt><dd>{sante.workflowsExecutes}</dd>
            </dl>
          </section>
        </>
      )}
    </div>
  )
}
