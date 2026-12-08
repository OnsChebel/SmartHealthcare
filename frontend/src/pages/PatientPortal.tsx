import { useCallback, useEffect, useState } from 'react'
import { api, dateFr, type Session } from '../api'
import { humaniser, messageUtilisateur } from '../libelles'
import { useTechnique } from '../technique'

type Patient = { patientId: string; nom: string; prenom: string; telephone: string; email: string; adresse: string; codeVignetteCNAM: string }
type Creneau = { id: string; medecin: string; specialite: string; dateHeure: string; disponible: boolean }
type RendezVous = { id: string; creneauId: string | null; medecin: string; specialite: string; dateHeure: string; motif: string | null; estUrgence: boolean; statut: string }
type Ordonnance = { id: string; dateEmission: string; medecinPrescripteur: string; active: boolean; medicaments: string[] }

const SPECIALITES = ['', 'Cardiologie', 'Médecine Générale', 'Pneumologie']

export default function PatientPortal({ session }: { session: Session }) {
  const technique = useTechnique()
  const [patientId, setPatientId] = useState(session.patientId ?? 'P001')
  const [profil, setProfil] = useState<Patient | null>(null)
  const [edition, setEdition] = useState<Patient | null>(null)
  const [creneaux, setCreneaux] = useState<Creneau[]>([])
  const [specialite, setSpecialite] = useState('')
  const [rdvs, setRdvs] = useState<RendezVous[]>([])
  const [ordonnances, setOrdonnances] = useState<Ordonnance[]>([])
  const [message, setMessage] = useState<{ ok: boolean; texte: string } | null>(null)
  const [deplacement, setDeplacement] = useState<string | null>(null)

  const charger = useCallback(async () => {
    try {
      const [p, c, r, o] = await Promise.all([
        api<Patient>(`/api/rest/patients/${patientId}`),
        api<Creneau[]>(`/api/rest/creneaux${specialite ? `?specialite=${encodeURIComponent(specialite)}` : ''}`),
        api<RendezVous[]>(`/api/rest/rendez-vous?patientId=${patientId}`),
        api<Ordonnance[]>(`/api/rest/patients/${patientId}/ordonnances`),
      ])
      setProfil(p)
      setCreneaux(c)
      setRdvs(r)
      setOrdonnances(o)
    } catch (e) {
      setMessage({ ok: false, texte: technique ? (e as Error).message : messageUtilisateur(e) })
    }
  }, [patientId, specialite, technique])

  useEffect(() => {
    charger()
  }, [charger])

  async function action(promesse: Promise<unknown>, succes: string) {
    try {
      await promesse
      setMessage({ ok: true, texte: succes })
      setDeplacement(null)
      await charger()
    } catch (e) {
      setMessage({ ok: false, texte: technique ? (e as Error).message : messageUtilisateur(e) })
    }
  }

  const reserver = (c: Creneau) =>
    action(api('/api/rest/rendez-vous', { method: 'POST', body: JSON.stringify({ patientId, creneauId: c.id, motif: 'Consultation' }) }),
      technique ? `Rendez-vous réservé avec ${c.medecin} (POST → 201 Created)` : `Rendez-vous confirmé avec ${c.medecin}.`)

  const deplacer = (rdvId: string, c: Creneau) =>
    action(api(`/api/rest/rendez-vous/${rdvId}`, { method: 'PUT', body: JSON.stringify({ creneauId: c.id }) }),
      technique ? 'Rendez-vous déplacé (PUT → 200, statut MODIFIE)' : 'Rendez-vous déplacé.')

  const annuler = (rdvId: string) =>
    action(api(`/api/rest/rendez-vous/${rdvId}`, { method: 'DELETE' }), technique ? 'Rendez-vous annulé (DELETE → 204, créneau libéré)' : 'Rendez-vous annulé, le créneau est de nouveau disponible.')

  const enregistrerProfil = () =>
    edition &&
    action(api(`/api/rest/patients/${patientId}`, {
      method: 'PUT',
      body: JSON.stringify({ telephone: edition.telephone, email: edition.email, adresse: edition.adresse }),
    }).then(() => setEdition(null)), technique ? 'Coordonnées mises à jour (PUT)' : 'Coordonnées mises à jour.')

  return (
    <div className="page">
      <div className="titre-page">
        <h1>Portail patient</h1>
        {technique && <span className="badge proto-rest">REST · JSON · CRUD</span>}
        {session.role !== 'PATIENT' && (
          <select value={patientId} onChange={(e) => setPatientId(e.target.value)}>
            {['P001', 'P002', 'P003', 'P004'].map((p) => <option key={p}>{p}</option>)}
          </select>
        )}
      </div>
      {message && <p className={message.ok ? 'succes' : 'erreur'}>{message.texte}</p>}

      <div className="grille">
        <section className="carte">
          <h2>Mon profil</h2>
          {profil && !edition && (
            <dl>
              <dt>Patient</dt><dd>{profil.prenom} {profil.nom} ({profil.patientId})</dd>
              <dt>Téléphone</dt><dd>{profil.telephone}</dd>
              <dt>E-mail</dt><dd>{profil.email}</dd>
              <dt>Adresse</dt><dd>{profil.adresse}</dd>
              <dt>Vignette CNAM</dt><dd>{profil.codeVignetteCNAM}</dd>
            </dl>
          )}
          {edition && (
            <div className="formulaire">
              <label>Téléphone<input value={edition.telephone} onChange={(e) => setEdition({ ...edition, telephone: e.target.value })} /></label>
              <label>E-mail<input value={edition.email ?? ''} onChange={(e) => setEdition({ ...edition, email: e.target.value })} /></label>
              <label>Adresse<input value={edition.adresse} onChange={(e) => setEdition({ ...edition, adresse: e.target.value })} /></label>
            </div>
          )}
          <div className="actions">
            {!edition ? (
              <button className="secondaire" onClick={() => setEdition(profil)}>Modifier mes coordonnées</button>
            ) : (
              <>
                <button onClick={enregistrerProfil}>Enregistrer</button>
                <button className="secondaire" onClick={() => setEdition(null)}>Annuler</button>
              </>
            )}
          </div>
        </section>

        <section className="carte">
          <h2>Mes ordonnances</h2>
          {ordonnances.map((o) => (
            <div key={o.id} className="ligne">
              <div>
                <strong>{o.id}</strong> · {o.dateEmission} · {o.medecinPrescripteur}
                <div className="discret">{o.medicaments.join(', ')}</div>
              </div>
              <span className={`pastille ${o.active ? 'vert' : 'gris'}`}>{o.active ? 'en cours' : 'terminée'}</span>
            </div>
          ))}
        </section>
      </div>

      <section className="carte">
        <h2>Mes rendez-vous</h2>
        {rdvs.length === 0 && <p className="discret">Aucun rendez-vous.</p>}
        {rdvs.map((r) => (
          <div key={r.id} className="ligne">
            <div>
              <strong>{dateFr(r.dateHeure)}</strong> · {r.medecin} ({r.specialite}) {r.estUrgence && <span className="pastille rouge">urgence</span>}
              <div className="discret">{technique ? `${r.id} · ` : ''}{r.motif ?? ''}</div>
            </div>
            <div className="actions">
              <span className={`pastille ${r.statut === 'ANNULE' ? 'gris' : 'vert'}`}>{technique ? r.statut : ({ CONFIRME: 'Confirmé', MODIFIE: 'Déplacé', ANNULE: 'Annulé' } as Record<string, string>)[r.statut] ?? humaniser(r.statut)}</span>
              {r.statut !== 'ANNULE' && !r.estUrgence && (
                <>
                  <button className="secondaire" onClick={() => setDeplacement(deplacement === r.id ? null : r.id)}>Déplacer</button>
                  <button className="danger" onClick={() => annuler(r.id)}>Annuler</button>
                </>
              )}
            </div>
          </div>
        ))}
      </section>

      <section className="carte">
        <div className="titre-section">
          <h2>{deplacement ? `Choisir le nouveau créneau pour ${deplacement}` : 'Créneaux disponibles'}</h2>
          <select value={specialite} onChange={(e) => setSpecialite(e.target.value)}>
            {SPECIALITES.map((s) => <option key={s} value={s}>{s || 'Toutes les spécialités'}</option>)}
          </select>
        </div>
        <div className="creneaux">
          {creneaux.slice(0, 18).map((c) => (
            <button key={c.id} className="creneau" onClick={() => (deplacement ? deplacer(deplacement, c) : reserver(c))}>
              <strong>{dateFr(c.dateHeure)}</strong>
              <span>{c.medecin}</span>
              <small>{c.specialite}</small>
            </button>
          ))}
        </div>
      </section>
    </div>
  )
}
