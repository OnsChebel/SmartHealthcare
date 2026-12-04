# Architecture — Smart Healthcare

## 1. Vue d'ensemble

```mermaid
flowchart TB
    UI["Client Web React :3000"] -->|HTTP JSON + JWT| GW["API Gateway :8888<br/>JWT · rôles · CORS · routage"]
    GW -->|/api/rest/**| REST["REST :8082<br/>Portail patient (JPA/H2)"]
    GW -->|/ws/**| SOAP["SOAP :8081<br/>Dossier patient & CNAM"]
    GW -->|/graphql| GQL["GraphQL :8083<br/>Tableau de bord"]
    GW -->|/api/orchestrateur/**| ORC["Orchestrateur :8084<br/>Processus d'urgence"]
    GW -->|/api/telemetrie/**| TEL["Télémétrie :8085 HTTP / :9090 gRPC"]
    IOT["Capteur IoT virtuel"] -->|gRPC streaming bidirectionnel| TEL
    TEL -->|gRPC streaming serveur : alertes| ORC
    ORC -->|SOAP consulterDossierPatient / verifierDroitsCNAM / emettreFeuilleDeSoins| SOAP
    ORC -->|REST POST /interventions| REST
    ORC -->|GraphQL mutation enregistrerInterventionUrgence| GQL
    GQL -->|REST profil, ordonnances| REST
    GQL -->|SOAP couverture, historique| SOAP
    GQL -->|gRPC unary constantes, alertes| TEL
```

## 2. Pourquoi ce protocole pour ce service ?

| Service | Protocole | Justification |
|---|---|---|
| Dossier patient & CNAM | **SOAP** | Système institutionnel « legacy » : contrat formel WSDL/XSD, typage fort, validation stricte, SOAP Fault normalisé, extensible WS-Security. |
| Portail patient | **REST** | Ressources CRUD simples (créneaux, rendez-vous, profil), verbes HTTP, codes de statut, cache, consommable par n'importe quel client. |
| Tableau de bord | **GraphQL** | Le médecin choisit les champs : une requête = profil + constantes + alertes + traitement + couverture. Pas d'over-fetching ni de multiples allers-retours. |
| Télémétrie | **gRPC** | Flux continu à faible latence (HTTP/2, Protobuf binaire), streaming bidirectionnel capteur ↔ centrale et streaming serveur pour pousser les alertes. |

## 3. Processus métier orchestré (style BPEL)

```mermaid
sequenceDiagram
    participant C as Capteur IoT
    participant T as Télémétrie (gRPC)
    participant O as Orchestrateur
    participant S as SOAP CNAM
    participant R as REST Portail
    participant G as GraphQL Dashboard
    C->>T: StreamVitals (flux de mesures)
    T-->>C: TelemetryAck (valide / alerte)
    T-->>O: SubscribeAlerts → MedicalAlert CRITIQUE
    Note over O: file priorisée (CRITIQUE avant HAUTE)
    O->>S: consulterDossierPatient
    O->>S: verifierDroitsCNAM
    O->>R: POST /api/rest/interventions
    alt patient COUVERT
        O->>S: emettreFeuilleDeSoins
    else NON_COUVERT ou SOAP indisponible
        Note over O: facturation différée — la prise en charge n'est JAMAIS bloquée
    end
    O->>G: mutation enregistrerInterventionUrgence
    Note over G: le médecin voit la fiche enrichie
```

| Étape | Activité BPEL équivalente | Protocole | En cas de panne |
|---|---|---|---|
| 1. Réception de l'alerte | `receive` | gRPC streaming serveur | reconnexion automatique (5 s) |
| 2. Dossier patient | `invoke` | SOAP | DEGRADE : statut administratif INCONNU, on continue |
| 3. Droits CNAM | `invoke` | SOAP | DEGRADE ; NON_COUVERT = on continue quand même |
| 4. Intervention | `invoke` | REST | DEGRADE : « à déclencher manuellement », le médecin est informé |
| 5. Facturation | `switch` + `invoke` | SOAP | ignorée si non couvert (régularisation ultérieure) |
| 6. Fiche tableau de bord | `invoke` | GraphQL | DEGRADE : fiche consultable dans l'historique du workflow |

## 4. Résilience

| Mécanisme | Où | Valeur |
|---|---|---|
| Timeout | tous les clients HTTP/SOAP | 2 s connexion, 3 s lecture |
| Deadline gRPC | client GraphQL → télémétrie | 2 s |
| Retry contrôlé | orchestrateur | 3 tentatives, backoff 300 ms × n, uniquement sur erreur technique |
| Circuit breaker | orchestrateur (par service) | ouvert après 3 échecs, 20 s, puis semi-ouvert |
| Mode dégradé | orchestrateur, GraphQL | le processus continue ; GraphQL renvoie une réponse partielle + `errors` |
| Idempotence | file de workflows | une alerte déjà reçue n'est pas retraitée |
| Reconnexion | abonnement gRPC | toutes les 5 s |

## 5. Sécurité

* Authentification **stateless** par JWT HS256 délivré par `POST /auth/login` (gateway).
* Autorisation par **rôle** à la gateway (PATIENT / MEDECIN / ADMIN) — voir `SecurityConfig`.
* Contrôle **propriétaire** dans le service REST : un patient ne lit que ses données (protection IDOR).
* La gateway **supprime** les en-têtes `X-User-*` envoyés par le client puis ajoute l'identité vérifiée.
* Validation des entrées : XSD (SOAP), Bean Validation (REST), schéma typé (GraphQL), validation métier (gRPC).
* Limite assumée (démo) : les ports des microservices sont publiés pour les tests avec SoapUI/Postman ;
  en production seuls la gateway et le frontend seraient exposés.

## 6. Données et cohérence

* Chaque microservice possède **ses propres données** (principe microservices) : H2 pour REST, mémoire pour les autres.
* Identifiant patient **commun** à tous les contrats : `P` + 3 chiffres (`P001`), validé partout.
* Dates : ISO-8601 (`xs:date` en SOAP, `LocalDateTime` en REST, `google.protobuf.Timestamp` en gRPC, `String` ISO en GraphQL).
* Statuts : énumérations dans les contrats (`StatutCouverture`, `Priorite`, `StatutRendezVous`, `NiveauRisque`…).
* Cohérence **à terme** (eventual consistency) : pas de transaction distribuée ; l'orchestrateur trace chaque étape.

## 7. SOA vs microservices dans ce projet

| SOA (cours ch. 2) | Ici |
|---|---|
| Contrat standardisé | WSDL, OpenAPI, SDL, .proto — les consommateurs génèrent leurs clients depuis le contrat du fournisseur |
| Couplage lâche | les services ne se connaissent pas entre eux ; seul l'orchestrateur compose |
| Composabilité / BPEL | l'orchestrateur = processus BPEL écrit en Java (receive / invoke / switch) |
| ESB (médiation, transformation) | partiellement : l'orchestrateur fait la médiation de protocole ; la gateway ne fait que router/sécuriser |
| Microservices | déploiement indépendant (1 conteneur par service), données propres, défaillance isolée |
