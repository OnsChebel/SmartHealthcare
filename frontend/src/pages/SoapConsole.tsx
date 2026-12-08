import { useState } from 'react'
import { API_URL, soap } from '../api'

const enveloppe = (corps: string) => `<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/"
                  xmlns:ins="http://healthcare.com/soap/insurance">
   <soapenv:Header/>
   <soapenv:Body>
${corps}
   </soapenv:Body>
</soapenv:Envelope>`

const MODELES: Record<string, string> = {
  verifierDroitsCNAM: enveloppe(`      <ins:verifierDroitsCNAMRequest>
         <ins:patientId>P001</ins:patientId>
         <ins:codeVignetteCNAM>CNAM-1001-2026</ins:codeVignetteCNAM>
         <ins:lettreCleActe>C</ins:lettreCleActe>
      </ins:verifierDroitsCNAMRequest>`),
  'verifierDroitsCNAM (non couvert)': enveloppe(`      <ins:verifierDroitsCNAMRequest>
         <ins:patientId>P003</ins:patientId>
         <ins:codeVignetteCNAM>CNAM-1003-2024</ins:codeVignetteCNAM>
         <ins:lettreCleActe>C</ins:lettreCleActe>
      </ins:verifierDroitsCNAMRequest>`),
  emettreFeuilleDeSoins: enveloppe(`      <ins:emettreFeuilleDeSoinsRequest>
         <ins:patientId>P001</ins:patientId>
         <ins:codeVignetteCNAM>CNAM-1001-2026</ins:codeVignetteCNAM>
         <ins:lettreCleActe>CS</ins:lettreCleActe>
         <ins:montantTotal>50.000</ins:montantTotal>
      </ins:emettreFeuilleDeSoinsRequest>`),
  consulterHistorique: enveloppe(`      <ins:consulterHistoriqueRequest>
         <ins:patientId>P001</ins:patientId>
      </ins:consulterHistoriqueRequest>`),
  comparerGaranties: enveloppe(`      <ins:comparerGarantiesRequest>
         <ins:regimeA>FILIERE_PRIVEE</ins:regimeA>
         <ins:regimeB>FILIERE_PUBLIQUE</ins:regimeB>
         <ins:lettreCleActe>CS</ins:lettreCleActe>
      </ins:comparerGarantiesRequest>`),
  consulterDossierPatient: enveloppe(`      <ins:consulterDossierPatientRequest>
         <ins:patientId>P001</ins:patientId>
      </ins:consulterDossierPatientRequest>`),
  'SOAP Fault : patient inconnu': enveloppe(`      <ins:consulterDossierPatientRequest>
         <ins:patientId>P999</ins:patientId>
      </ins:consulterDossierPatientRequest>`),
  'SOAP Fault : XML non conforme au XSD': enveloppe(`      <ins:verifierDroitsCNAMRequest>
         <ins:patientId>PATIENT-1</ins:patientId>
         <ins:codeVignetteCNAM>XYZ</ins:codeVignetteCNAM>
         <ins:lettreCleActe>C</ins:lettreCleActe>
      </ins:verifierDroitsCNAMRequest>`),
}

/** Indente grossièrement une réponse XML pour la lecture. */
function formater(xml: string) {
  let niveau = 0
  return xml
    .replace(/>\s*</g, '>\n<')
    .split('\n')
    .map((ligne) => {
      if (ligne.match(/^<\//)) niveau = Math.max(niveau - 1, 0)
      const indent = '  '.repeat(niveau)
      if (ligne.match(/^<[^!?/][^>]*[^/]>$/) && !ligne.match(/<\/.+>$/)) niveau++
      return indent + ligne
    })
    .join('\n')
}

export default function SoapConsole() {
  const [modele, setModele] = useState('verifierDroitsCNAM')
  const [requete, setRequete] = useState(MODELES.verifierDroitsCNAM)
  const [reponse, setReponse] = useState<{ status: number; texte: string } | null>(null)

  return (
    <div className="page">
      <div className="titre-page">
        <h1>Assurance maladie : console d’administration</h1>
        <span className="badge proto-soap">SOAP 1.1 · document/literal · XSD</span>
        <a href={`${API_URL}/ws/insurance.wsdl`} target="_blank" rel="noreferrer">Ouvrir le WSDL</a>
      </div>
      <div className="grille">
        <section className="carte">
          <h2>Requête à l’assurance maladie</h2>
          <select value={modele} onChange={(e) => { setModele(e.target.value); setRequete(MODELES[e.target.value]) }}>
            {Object.keys(MODELES).map((m) => <option key={m}>{m}</option>)}
          </select>
          <textarea className="code" rows={16} value={requete} onChange={(e) => setRequete(e.target.value)} />
          <button onClick={async () => setReponse(await soap(requete))}>Envoyer la requête</button>
        </section>
        <section className="carte">
          <h2>Réponse {reponse && <span className={`pastille ${reponse.status === 200 ? 'vert' : 'rouge'}`}>HTTP {reponse.status}</span>}</h2>
          <pre className="code">{reponse ? formater(reponse.texte) : '—'}</pre>
        </section>
      </div>
    </div>
  )
}
