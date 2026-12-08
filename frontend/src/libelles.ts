// Vocabulaire métier affiché aux médecins et aux patients.
// Les valeurs techniques renvoyées par les services (ex. NON_COUVERT, RECEPTION_ALERTE) sont traduites ici.
// Le « mode technique » (pied de page) permet de revoir les termes d'origine pendant la démonstration.

const TYPES_ALERTE: Record<string, string> = {
  TACHYCARDIE: 'Tachycardie',
  BRADYCARDIE: 'Bradycardie',
  DESATURATION: 'Baisse du taux d’oxygène',
  HYPERTHERMIE: 'Forte fièvre',
  HYPOTENSION: 'Tension trop basse',
  HYPERTENSION: 'Tension trop élevée',
  DETRESSE_RESPIRATOIRE: 'Détresse respiratoire',
  CHUTE: 'Chute détectée',
}

export function typeAlerte(t: string): string {
  return TYPES_ALERTE[t] ?? humaniser(t)
}

export function typesAlerte(types: string[]): string {
  return types.map(typeAlerte).join(', ')
}

export function humaniser(valeur: string | null | undefined): string {
  if (!valeur) return '—'
  const texte = valeur.replace(/_/g, ' ').toLowerCase()
  return texte.charAt(0).toUpperCase() + texte.slice(1)
}

const PRIORITES: Record<string, string> = { CRITIQUE: 'Critique', HAUTE: 'Haute', MOYENNE: 'Moyenne', BASSE: 'Basse' }
export const priorite = (p: string) => PRIORITES[p] ?? humaniser(p)

const RISQUES: Record<string, string> = { FAIBLE: 'Faible', MODERE: 'Modéré', ELEVE: 'Élevé', CRITIQUE: 'Critique' }
export const risque = (r: string) => RISQUES[r] ?? humaniser(r)

export function couverture(statut: string): string {
  if (statut === 'COUVERT') return 'Assuré (CNAM)'
  if (statut === 'NON_COUVERT') return 'Non couvert'
  return 'Droits à vérifier'
}

export function priseEnCharge(statut: string): string {
  if (statut === 'AMBULANCE_ENVOYEE') return 'Ambulance envoyée'
  if (statut === 'CONSULTATION_PLANIFIEE') return 'Consultation planifiée'
  if (statut === 'A_DECLENCHER_MANUELLEMENT') return 'À déclencher par la régulation'
  return humaniser(statut)
}

export function statutUrgence(statut: string): string {
  if (statut === 'TERMINE') return 'Prise en charge terminée'
  if (statut === 'TERMINE_MODE_DEGRADE') return 'Prise en charge terminée, facturation à régulariser'
  if (statut === 'EN_COURS') return 'En cours'
  return humaniser(statut)
}

const ETAPES: Record<string, string> = {
  RECEPTION_ALERTE: 'Alerte reçue',
  CONSULTER_DOSSIER_PATIENT: 'Dossier du patient consulté',
  VERIFIER_DROITS_CNAM: 'Droits d’assurance maladie vérifiés',
  DECLENCHER_INTERVENTION: 'Ambulance déclenchée',
  EMETTRE_FEUILLE_DE_SOINS: 'Feuille de soins émise',
  PUBLIER_FICHE_TABLEAU_DE_BORD: 'Fiche d’urgence transmise au médecin',
}
export const etape = (nom: string) => ETAPES[nom] ?? humaniser(nom)

export function statutEtape(statut: string): string {
  if (statut === 'OK') return 'Fait'
  if (statut === 'DEGRADE') return 'À régulariser'
  if (statut === 'IGNOREE') return 'Reporté'
  if (statut === 'ECHEC') return 'Échec'
  return humaniser(statut)
}

// Message d'étape pour les cas « non nominaux » : les textes d'origine parlent de circuit, de SOAP, de vignette…
export function messageEtape(nom: string, statut: string, messageOriginal: string): string {
  if (statut === 'DEGRADE') {
    if (nom === 'CONSULTER_DOSSIER_PATIENT') return 'Le service d’assurance maladie ne répond pas : la prise en charge continue, les droits seront vérifiés plus tard.'
    if (nom === 'VERIFIER_DROITS_CNAM') return 'Droits non vérifiés pour le moment : la prise en charge continue.'
    if (nom === 'DECLENCHER_INTERVENTION') return 'Ambulance à déclencher manuellement par la régulation.'
    if (nom === 'EMETTRE_FEUILLE_DE_SOINS') return 'Feuille de soins à émettre plus tard.'
    if (nom === 'PUBLIER_FICHE_TABLEAU_DE_BORD') return 'Fiche d’urgence consultable dans l’historique des urgences.'
  }
  if (statut === 'IGNOREE') {
    if (nom === 'VERIFIER_DROITS_CNAM') return 'Vérification des droits reportée : le dossier du patient n’est pas disponible.'
    if (nom === 'EMETTRE_FEUILLE_DE_SOINS') {
      return /déjà gérée/i.test(messageOriginal)
        ? 'Feuille de soins déjà gérée pour l’intervention en cours.'
        : 'Facturation reportée : elle sera régularisée après la prise en charge du patient.'
    }
  }
  if (nom === 'DECLENCHER_INTERVENTION' && /DÉJÀ OUVERTE/i.test(messageOriginal)) {
    return 'Une ambulance est déjà en route pour ce patient : l’aggravation est rattachée à l’intervention en cours, aucune seconde ambulance n’est envoyée.'
  }
  if (nom === 'DECLENCHER_INTERVENTION' && statut === 'OK') return 'Ambulance envoyée auprès du patient.'
  if (nom === 'VERIFIER_DROITS_CNAM' && /NON COUVERT/i.test(messageOriginal)) {
    return 'Patient non couvert (droits expirés) : prise en charge maintenue, l’urgence vitale prime.'
  }
  return messageOriginal
}

export function sourceAlerte(source: string): string {
  if (/grpc/i.test(source)) return 'détectée par le capteur'
  if (/http|manuel/i.test(source)) return 'déclarée manuellement'
  return source
}

export function duree(ms: number | null | undefined): string {
  if (ms == null) return '…'
  if (ms < 1000) return 'moins d’une seconde'
  return `${(ms / 1000).toFixed(1).replace('.', ',')} s`
}

const SERVICES: Record<string, string> = {
  soap: 'Assurance maladie (CNAM)',
  rest: 'Rendez-vous et dossiers patients',
  graphql: 'Tableau de bord médical',
  grpc: 'Surveillance des capteurs',
}
export const service = (nom: string) => SERVICES[nom.toLowerCase()] ?? nom

export function etatConnexion(etat: string, jusqua: string | null, formater: (d: string | null) => string): string {
  if (etat === 'FERME') return 'Fonctionne normalement'
  if (etat === 'OUVERT') return `Suspendu temporairement${jusqua ? ` jusqu’à ${formater(jusqua)}` : ''}, nouvel essai automatique`
  return 'Reprise en cours (test de la connexion)'
}

const CHAMPS: Record<string, string> = {
  couverture: 'la couverture sociale',
  dernieresConstantes: 'les constantes en direct',
  alertesRecentes: 'les alertes récentes',
  traitementEnCours: 'le traitement en cours',
  interventions: 'les interventions d’urgence',
}
export function champIndisponible(chemin?: string[]): string {
  const dernier = chemin?.[chemin.length - 1] ?? ''
  return CHAMPS[dernier] ?? 'certaines informations'
}

// Termes des mesures rejetées (renvoyés par la télémétrie sous forme technique).
export function raisonRejet(raison: string): string {
  return raison
    .replace(/frequence_cardiaque/g, 'fréquence cardiaque')
    .replace(/frequence_respiratoire/g, 'fréquence respiratoire')
    .replace(/tension_systolique/g, 'tension systolique')
    .replace(/saturation_oxygene/g, 'saturation en oxygène')
    .replace(/patient_id/g, 'identifiant patient')
    .replace(/temperature/g, 'température')
    .replace(/manquant/g, 'non transmise')
}

export function messageUtilisateur(e: unknown): string {
  const texte = e instanceof Error ? e.message : String(e)
  return texte.replace(/^\d{3} - /, '')
}

export function dateFinValidite(date: string | null): string {
  if (!date) return '—'
  const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(date)
  return m ? `${m[3]}/${m[2]}/${m[1]}` : date
}
