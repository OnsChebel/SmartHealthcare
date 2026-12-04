# Démonstration (≈ 15 min) et préparation au jury

## 0. Avant la séance (la veille)

```powershell
docker compose up --build -d        # construit les images (long la 1re fois) ; à faire AVANT la séance
docker compose ps                   # 7 conteneurs "running"
.\mvnw.cmd clean verify             # garder les rapports target/surefire-reports comme preuve
```
Ouvrir à l'avance : http://localhost:3000 · http://localhost:8082/swagger-ui.html · http://localhost:8083/graphiql ·
SoapUI avec le projet importé depuis `http://localhost:8081/ws/insurance.wsdl` · un terminal sur `docker compose logs -f orchestrator-service`.

## 1. Déroulé

| Minute | Ce qu'on montre | Ce qu'on dit |
|---|---|---|
| 0-2 | Schéma d'architecture (README) + `docker compose ps` | 4 protocoles, 1 conteneur par service, gateway = point d'entrée unique, orchestrateur = processus métier. |
| 2-4 | **Contrats** : WSDL dans le navigateur, Swagger UI, GraphiQL (onglet Docs), `telemetry.proto` | Contract-first : le XSD et le .proto sont la source de vérité, les consommateurs génèrent leurs clients. |
| 4-6 | **Login** `sami` → portail patient : réserver, déplacer, annuler (REST) | Verbes HTTP + codes 201/200/204/409 ; un patient ne voit que ses données (403 sinon). |
| 6-10 | **Workflow d'urgence** : `dr.benali` → Télémétrie → P001 → « Détresse » → Workflows (timeline) → Tableau de bord | gRPC bidirectionnel → alerte priorisée (score) → poussée en streaming serveur → SOAP → REST → SOAP → GraphQL. Montrer les badges de protocole sur chaque étape. |
| 10-11 | **Patient non couvert** : P003 | NON_COUVERT mais ambulance envoyée ; facturation différée. Règle : l'administratif ne bloque jamais l'urgence. |
| 11-13 | **Panne** : `docker compose stop soap-insurance-service` → 4 alertes → État des services | Retry, circuit breaker ouvert, mode dégradé, réponse GraphQL partielle. `docker compose start …` → retour à FERME. |
| 13-14 | **Console SOAP** (admin) : requête valide puis « XML non conforme » et « patient inconnu » | SOAP Fault Client : validation XSD automatique et faults métier typés. |
| 14-15 | `mvnw verify` (rapport) + simulateur en CLI `--scenario INVALIDE` | 49 tests automatisés ; données invalides rejetées sans couper le flux gRPC. |

## 2. Preuves à conserver (captures / logs)

- [ ] SOAP : requête + réponse XML (SoapUI) ; SOAP Fault `PATIENT_INCONNU` ; WSDL affiché
- [ ] REST : Swagger UI ; réponse 201 avec en-tête `Location` ; 409 `problem+json`
- [ ] GraphQL : requête + résultat dans GraphiQL ; réponse partielle avec `errors`
- [ ] gRPC : sortie du simulateur (`<- ALERTE CRITIQUE …`) ; grpcurl `GetLatestVitals`
- [ ] Gateway : log `[Gateway] POST /graphql -> route 'graphql-tableau-de-bord' (utilisateur=dr.benali, rôle=MEDECIN)` ; 401 / 403
- [ ] Orchestration : timeline d'un workflow `TERMINE` et d'un workflow `TERMINE_MODE_DEGRADE`
- [ ] Docker : `docker compose ps`
- [ ] Tests : `target/surefire-reports` ou sortie console `Tests run: …, Failures: 0`

## 3. Questions probables du jury

**Pourquoi SOAP pour ce service ?**
Il simule un système institutionnel (CNAM, dossier patient) où l'on veut un contrat **strict et formel** : XSD typé
(motifs, énumérations, décimaux), validation automatique des messages, SOAP Fault normalisé, et extensibilité sécurité
(WS-Security dans le Header). C'est typiquement ce qu'exposent les systèmes « legacy » à intégrer.

**Différence SOAP / REST ?**
SOAP est un **protocole** : enveloppe XML, opérations (style RPC/document), contrat WSDL obligatoire, transport souvent HTTP POST.
REST est un **style d'architecture** : des ressources identifiées par des URI, manipulées avec les verbes HTTP, sans état,
formats libres (JSON), codes de statut HTTP. SOAP = plus rigide et outillé ; REST = plus léger et simple à consommer.

**Pourquoi GraphQL plutôt que plusieurs endpoints REST ?**
Le tableau de bord a besoin de données de 4 sources. En REST il faudrait 5 appels (profil, ordonnances, couverture,
constantes, alertes) et on recevrait des champs inutiles (over-fetching). En GraphQL, **une requête** décrit exactement
les champs voulus, et chaque champ distant n'est résolu que s'il est demandé (démontré par un test : sans « couverture », SOAP n'est pas appelé).

**Pourquoi gRPC pour la télémétrie ? Différence REST / gRPC ?**
gRPC utilise HTTP/2 (multiplexage, connexion persistante) et Protobuf (binaire compact, typé, généré). Surtout, il offre
le **streaming** : le capteur envoie un flux continu (bidirectionnel) et l'orchestrateur reçoit les alertes poussées
(streaming serveur). REST = requête/réponse texte ; il faudrait du polling. Inconvénient de gRPC : pas utilisable
directement depuis un navigateur → façade HTTP pour le client Web.

**Qu'est-ce qu'un contrat de service ? Rôle du WSDL ?**
Le contrat décrit ce qu'offre un service indépendamment de son code : opérations, messages, types, erreurs, adresse.
Le WSDL est le contrat SOAP : `types` (XSD), `message`, `portType` (opérations abstraites), `binding` (SOAP, document/literal),
`service` (adresse). Il permet de générer un client (wsimport / JAXB) dans n'importe quel langage.

**Différence WSDL / OpenAPI / SDL / .proto ?**
Tous sont des contrats. WSDL = SOAP/XML ; OpenAPI = REST/JSON (endpoints, verbes, codes, schémas) ; SDL = schéma GraphQL
(types, Query, Mutation) ; `.proto` = messages Protobuf + services RPC gRPC, compilé par `protoc` pour générer les stubs.

**Qu'est-ce que l'interopérabilité ?**
La capacité de systèmes hétérogènes (langages, protocoles, formats) à échanger et collaborer. Ici : un même processus
combine XML/SOAP, JSON/REST, GraphQL et Protobuf/gRPC. Preuve supplémentaire : le WSDL est lisible par une bibliothèque Python (zeep).

**Pourquoi une API Gateway ?**
Point d'entrée unique : le client ne connaît qu'une adresse ; routage vers les services ; sécurité centralisée (JWT, rôles,
CORS) au lieu de la dupliquer dans chaque service ; journalisation ; possibilité d'ajouter rate limiting ou cache.

**Différence SOA / microservices ?**
Les microservices sont une évolution de la SOA : services plus fins, **déployables indépendamment**, chacun avec ses
**propres données**, communication légère, souvent conteneurisés. La SOA classique s'appuie davantage sur un ESB central et
des processus BPEL. Notre projet garde les principes SOA (contrat, couplage lâche, composition) avec un déploiement microservices.

**Rôle de l'orchestrateur ? Orchestration ou chorégraphie ?**
Il porte le **processus métier** (comme un processus BPEL : receive, invoke, switch) : il appelle les services dans l'ordre,
prend les décisions (couvert ou non) et trace chaque étape. C'est de l'**orchestration** (un chef d'orchestre) et non de la
chorégraphie (chaque service réagirait seul à des événements).

**Comment gérez-vous les erreurs entre plusieurs services ? Que se passe-t-il si SOAP tombe ?**
Distinction erreur **métier** (SOAP Fault, 4xx : pas de retry) / erreur **technique** (timeout, connexion : retry 3 fois avec
backoff, puis circuit breaker). Si SOAP tombe : statut administratif `INCONNU`, l'ambulance est quand même envoyée,
la facturation est différée, l'étape est marquée `DEGRADE`, et après 3 échecs le circuit s'ouvre (on n'attend plus de timeout).

**Comment garantissez-vous la cohérence des données ?**
Dans un service : transactions (`@Transactional`) et verrou optimiste (`@Version`) contre la double réservation.
Entre services : pas de transaction distribuée (2PC) ; identifiants communs validés partout, idempotence des alertes,
historique traçable du workflow, cohérence à terme (une facturation différée est régularisée plus tard).

**Comment tester indépendamment chaque service ?**
Chaque service a ses tests (`mvnw verify` dans son dossier) ; les dépendances sont **simulées** : Mockito pour les clients,
serveur gRPC in-process, MockMvc, MockWebServiceClient, base H2 en mémoire. Les tests de contrat vérifient le WSDL publié,
le document OpenAPI et le schéma GraphQL.

## 4. Simulation d'évaluation

Demander à Claude : « Lance la simulation d'évaluation » — une question à la fois, correction et meilleure réponse.
