# Smart Healthcare — Hôpital connecté & suivi de santé à domicile

Projet **Service Oriented Computing** — 3ème année ING GINF, 2026-2027.
Plateforme de services **interopérables** : 4 microservices utilisant 4 protocoles différents (SOAP, REST, GraphQL, gRPC),
un **orchestrateur** qui exécute un vrai processus métier, une **API Gateway** sécurisée (JWT + rôles) et un **client Web unique**.

> ⚠️ Toutes les données sont **fictives** et les seuils médicaux sont **pédagogiques** : ce n'est pas un dispositif médical.

---

## 1. Architecture en une image

```
                         Client Web (React) :3000
                                   │  HTTPS/JSON + JWT
                                   ▼
                    API Gateway (Spring Cloud Gateway) :8888
          JWT · rôles PATIENT/MEDECIN/ADMIN · CORS · routage · X-User-Id
     ┌──────────────┬──────────────┼───────────────┬──────────────────┐
     ▼              ▼              ▼               ▼                  ▼
  SOAP :8081     REST :8082    GraphQL :8083   Orchestrateur :8084  Télémétrie :8085 (HTTP)
  CNAM/dossier   portail/RDV   tableau de bord processus d'urgence           :9090 (gRPC)
     ▲              ▲              ▲   │  ▲  │                          ▲   │
     │              │              │   │  │  └── abonnement gRPC ───────┘   │
     │              └── REST ──────┤   │  └─── invoke SOAP/REST/GraphQL      │
     └──────────── SOAP ───────────┤   │                                     │
                                   └── gRPC (constantes, alertes) ───────────┘
                                                              ▲ streaming bidirectionnel
                                                    Capteur IoT virtuel (gRPC)
```

| Service | Protocole | Port | Rôle | Contrat |
|---|---|---|---|---|
| `soap-insurance-service` | SOAP 1.1 (Spring-WS, contract-first) | 8081 | Dossier patient, droits CNAM, feuilles de soins | `/ws/insurance.wsdl` |
| `rest-patient-service` | REST/JSON (Spring MVC + JPA/H2) | 8082 | Portail patient : créneaux, RDV (CRUD), profil, ordonnances, interventions | `/v3/api-docs`, `/swagger-ui.html` |
| `graphql-dashboard-service` | GraphQL (Spring for GraphQL) | 8083 | Tableau de bord : consolide REST + SOAP + gRPC | `/graphql/schema`, `/graphiql` |
| `telemetry-grpc-service` | gRPC (grpc-java) + façade HTTP | 9090 / 8085 | Télémétrie IoT, détection de seuils, **priorisation** des alertes | `telemetry.proto` |
| `orchestrator-service` | client des 4 protocoles | 8084 | Processus métier d'urgence, **résilience**, traçabilité | `/api/orchestrateur/**` |
| `api-gateway` | HTTP (Spring Cloud Gateway) | 8888 | Point d'entrée unique, JWT, rôles, CORS | `/auth/login` |
| `iot-sensor-simulator` | client gRPC (CLI) | — | Capteur IoT virtuel (script) | — |
| `frontend` | React + Vite | 3000 | Client Web unique | — |

Détails : [`docs/architecture.md`](docs/architecture.md) · Contrats : [`docs/contrats.md`](docs/contrats.md) ·
Tests : [`docs/tests.md`](docs/tests.md) · Démonstration & questions du jury : [`docs/demo.md`](docs/demo.md)

## 2. Comptes de démonstration

| Identifiant | Mot de passe | Rôle | Accès |
|---|---|---|---|
| `sami` | `patient123` | PATIENT (P001) | Portail patient (uniquement SES données) |
| `leila` | `patient123` | PATIENT (P002) | Portail patient |
| `dr.benali` | `medecin123` | MEDECIN | Portail, tableau de bord, alertes, workflows, santé |
| `admin` | `admin123` | ADMIN | Tout + console SOAP |

Patients fictifs : **P001** (couvert, 80 %), **P002** (filière privée, 50 %), **P003** (droits **expirés** → non couvert), **P004** (couvert).

## 3. Lancer le projet avec Docker (recommandé)

Prérequis : Docker Desktop démarré (≈ 4 Go de RAM alloués).

```powershell
# depuis la racine du projet
docker compose up --build -d          # 1er build : 5 à 10 min (téléchargement des dépendances Maven)
docker compose ps                     # tous les conteneurs doivent être "running"
docker compose logs -f orchestrator-service   # suivre le workflow d'urgence
```

Puis ouvrir **http://localhost:3000**.

Capteur IoT en ligne de commande (vrai client gRPC) :
```powershell
docker compose run --rm iot-sensor --patient P001 --scenario MIXTE --nombre 10 --intervalle 1000
# scénarios : NORMAL | CRITIQUE | CHUTE | INVALIDE | MIXTE
```

Arrêter un service pour la démo de résilience :
```powershell
docker compose stop soap-insurance-service     # puis déclencher une alerte → mode dégradé
docker compose start soap-insurance-service
```

Tout arrêter : `docker compose down`.

## 4. Lancer sans Docker (IntelliJ / terminal)

Prérequis : JDK 21, Node.js ≥ 20.19.

```powershell
.\mvnw.cmd clean verify                     # compile + teste TOUS les services (Windows)
# ./mvnw clean verify                       # (Linux / macOS / Git Bash)
```

Démarrer dans cet ordre (un terminal par service, ou « Run » dans IntelliJ) :
```powershell
cd soap-insurance-service;     .\mvnw.cmd spring-boot:run
cd rest-patient-service;       .\mvnw.cmd spring-boot:run
cd telemetry-grpc-service;     .\mvnw.cmd spring-boot:run
cd graphql-dashboard-service;  .\mvnw.cmd spring-boot:run
cd orchestrator-service;       .\mvnw.cmd spring-boot:run
cd api-gateway;                .\mvnw.cmd spring-boot:run
cd frontend; npm install; npm run dev      # http://localhost:3000
```
Simulateur : `cd iot-sensor-simulator; .\mvnw.cmd package; java -jar target\iot-sensor-simulator.jar --scenario CRITIQUE`

> Les services se tolèrent mutuellement au démarrage : l'orchestrateur se reconnecte tout seul au flux gRPC
> et les appels utilisent timeout + retry + circuit breaker.

## 5. Tests

| Commande | Ce qui est testé |
|---|---|
| `.\mvnw.cmd clean verify` | Tests unitaires + tests de contrat + tests d'intégration de chaque service |
| Collection Postman `docs/postman/` | Scénarios de bout en bout via la gateway (Newman possible) |
| `docs/tests.md` | Stratégie complète, 6 scénarios métier, fiches PASS/FAIL à remplir |

## 6. Organisation du dépôt

```
├── soap-insurance-service/      SOAP  : XSD (source de vérité) → JAXB → WSDL ; SOAP Faults ; validation XSD
├── rest-patient-service/        REST  : contrôleurs, service transactionnel, JPA/H2, ProblemDetail, OpenAPI
├── telemetry-grpc-service/      gRPC  : telemetry.proto (source de vérité), serveur, moteur d'alertes
├── iot-sensor-simulator/        gRPC  : capteur virtuel (stub asynchrone, streaming bidirectionnel)
├── graphql-dashboard-service/   GraphQL : schema.graphqls, résolveurs, clients REST/SOAP/gRPC
├── orchestrator-service/        Processus métier d'urgence + résilience + historique traçable
├── api-gateway/                 Routage + sécurité JWT/rôles
├── frontend/                    Client Web React
├── docs/                        architecture, contrats (WSDL, OpenAPI, SDL, .proto), tests, démo
├── docker-compose.yml
└── pom.xml                      POM agrégateur (build de tous les modules)
```

## 📄 Présentation du projet

[![Présentation PDF](https://img.shields.io/badge/Pr%C3%A9sentation-Ouvrir_le_PDF-DD6682?style=for-the-badge)](docs/Smart_Healthcare_Presentation.pdf)
![SOAP](https://img.shields.io/badge/SOAP-0B352D?style=flat-square)
![REST](https://img.shields.io/badge/REST-78C0B5?style=flat-square)
![GraphQL](https://img.shields.io/badge/GraphQL-DD6682?style=flat-square)
![gRPC](https://img.shields.io/badge/gRPC-662708?style=flat-square)
![Docker](https://img.shields.io/badge/Docker-0B352D?style=flat-square)

> [!IMPORTANT]
> La présentation du projet est dans le dossier **docs** : [Smart_Healthcare_Presentation.pdf](docs/Smart_Healthcare_Presentation.pdf)

> [!NOTE]
> Elle présente l'architecture (SOAP, REST, GraphQL, gRPC, orchestration, API Gateway, Docker), le workflow d'urgence et les preuves d'exécution.
