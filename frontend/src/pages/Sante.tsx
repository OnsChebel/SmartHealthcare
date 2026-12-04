import { useCallback, useEffect, useState } from 'react'
import { api, dateFr } from '../api'

type Disjoncteur = { service: string; etat: 'FERME' | 'OUVERT' | 'SEMI_OUVERT'; echecsConsecutifs: number; ouvertJusqua: string | null; derniereErreur: string | null }
type Sante = {
  services: Record<string, 'UP' | 'DOWN'>
  disjoncteurs: Disjoncteur[]
  abonnementAlertesGrpc: { abonne: boolean; etatCanal: string; derniereAlerteRecue: string | null; derniereErreur: string | null }
  alertesEnAttente: number
  workflowsExecutes: number
}

export default function SantePage() {
  const [sante, setSante] = useState<Sante | null>(null)
  const [erreur, setErreur] = useState<string | null>(null)

  const charger = useCallback(async () => {
    try {
      setSante(await api<Sante>('/api/orchestrateur/sante'))
      setErreur(null)
    } catch (e) {
      setErreur(`Orchestrateur injoignable : ${(e as Error).message}`)
    }
  }, [])

  useEffect(() => {
    charger()
    const t = setInterval(charger, 3000)
    return () => clearInterval(t)
  }, [charger])

  return (
    <div className="page">
      <div className="titre-page">
        <h1>État des services</h1>
        <span className="badge proto-résilience">timeout · retry · circuit breaker</span>
      </div>
      <p className="discret">
        Pour la démonstration : <code>docker compose stop soap-insurance-service</code> puis déclenchez une alerte. Le workflow
        continue en mode dégradé et le disjoncteur SOAP s'ouvre après 3 échecs.
      </p>
      {erreur && <p className="erreur">{erreur}</p>}
      {sante && (
        <>
          <div className="kpis">
            {Object.entries(sante.services).map(([nom, etat]) => (
              <div key={nom} className={`kpi ${etat === 'UP' ? 'kpi-ok' : 'kpi-ko'}`}>
                <span>{etat}</span>service {nom}
              </div>
            ))}
          </div>
          <section className="carte">
            <h2>Disjoncteurs (circuit breakers) de l'orchestrateur</h2>
            {sante.disjoncteurs.map((d) => (
              <div key={d.service} className="ligne">
                <div>
                  <strong>{d.service}</strong> · {d.echecsConsecutifs} échec(s) consécutif(s)
                  {d.derniereErreur && <div className="discret">{d.derniereErreur}</div>}
                </div>
                <span className={`pastille ${d.etat === 'FERME' ? 'vert' : d.etat === 'OUVERT' ? 'rouge' : 'orange'}`}>
                  {d.etat}{d.ouvertJusqua ? ` jusqu'à ${dateFr(d.ouvertJusqua)}` : ''}
                </span>
              </div>
            ))}
          </section>
          <section className="carte">
            <h2>Abonnement gRPC aux alertes</h2>
            <dl>
              <dt>Abonné</dt><dd>{sante.abonnementAlertesGrpc.abonne ? 'oui' : 'non (reconnexion automatique toutes les 5 s)'}</dd>
              <dt>État du canal</dt><dd>{sante.abonnementAlertesGrpc.etatCanal}</dd>
              <dt>Dernière alerte</dt><dd>{dateFr(sante.abonnementAlertesGrpc.derniereAlerteRecue)}</dd>
              <dt>Alertes en file</dt><dd>{sante.alertesEnAttente}</dd>
              <dt>Workflows exécutés</dt><dd>{sante.workflowsExecutes}</dd>
            </dl>
          </section>
        </>
      )}
    </div>
  )
}
