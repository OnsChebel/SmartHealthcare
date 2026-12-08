import { createContext, useContext, useState, type ReactNode } from 'react'

// « Mode technique » : affiche les protocoles (SOAP, REST, GraphQL, gRPC), les identifiants et les temps en ms.
// Désactivé par défaut : l'interface s'adresse à des médecins. Il sert aux démonstrations devant l'enseignante.
const CLE = 'smart-healthcare-mode-technique'

const Contexte = createContext<boolean>(false)

export function useTechnique(): boolean {
  return useContext(Contexte)
}

export function lireModeTechnique(): boolean {
  try {
    return sessionStorage.getItem(CLE) === '1'
  } catch {
    return false
  }
}

export function ecrireModeTechnique(actif: boolean) {
  try {
    sessionStorage.setItem(CLE, actif ? '1' : '0')
  } catch {
    /* stockage indisponible */
  }
}

export function FournisseurTechnique({ valeur, children }: { valeur: boolean; children: ReactNode }) {
  return <Contexte.Provider value={valeur}>{children}</Contexte.Provider>
}

export function useEtatTechnique(): [boolean, (v: boolean) => void] {
  const [actif, setActif] = useState(lireModeTechnique())
  return [actif, (v) => { ecrireModeTechnique(v); setActif(v) }]
}
