# Index Documentaire — ASPEN Identity Service

> Généré le `2026-12-15` lors de la Phase 1 d'initialisation du Master Development Prompt ([`docs/PRD_ASPEN_Identity_Service_MVP_v1.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/PRD_ASPEN_Identity_Service_MVP_v1.md)).  
> Index machine complet : [`DOCUMENT_INDEX.json`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/DOCUMENT_INDEX.json) · Empreintes SHA-256 : [`SOURCE_MANIFEST.json`](file:///d:/ECE/FGP/Aspen/identity-service/docs/implementation/SOURCE_MANIFEST.json).

---

## 1. Sources attendues vs sources réellement présentes

| Source attendue (Prompt §3) | État réel | Détail / Impact |
|---|---|---|
| `docs/prd/` (`01_PRD/`, `02_Referentiels/`, ..., `08_Governance/`) | **ABSENT** | Le répertoire `docs/prd/` n'existe pas. Le référentiel incrémental a été fourni à la racine de `docs/` via [`ASPEN_Identity_PRD.pdf`](file:///d:/ECE/FGP/Aspen/identity-service/docs/ASPEN_Identity_PRD.pdf) (116 pages, `DRAFT_FOR_REVIEW`) et [`Referentiel.xlsx`](file:///d:/ECE/FGP/Aspen/identity-service/docs/Referentiel.xlsx) (10 onglets). |
| `docs/PRD_ASPEN_Identity_Service_MVP_v1.md` | **MODIFIÉ LOCALEMENT** | Le fichier a été remplacé dans le working tree Git par le *Master Development Prompt* (680 lignes) sans commit ; sa version précédente (PRD MVP v1) reste dans l'historique Git (`HEAD`). |
| `docs/PRD_ASPEN_Identity_Service_Nouvelles_Fonctionnalites_v1_0.md` (+ 7 autres PRD/prompts) | **SUPPRIMÉ (non commité)** | Marqués `deleted` dans `git status` (`PRD_ASPEN_Identity_Service_Nouvelles_Fonctionnalites_v1_0.md`, `v1_6.md`, `PRD_ASPEN_Integration_Keycloak_*`, `PRD_ASPEN_Integration_Security_Service_*`, `PROMPT_*`). |

---

## 2. Inventaire des sources indexées par niveau d'autorité

| Niveau d'autorité | Document | Statut | Portée |
|---|---|---|---|
| **1 — Gouvernance & Arbitrages validés** | [`AGENTS.md`](file:///d:/ECE/FGP/Aspen/identity-service/AGENTS.md) | `NORMATIVE` | Règles non négociables d'architecture, sécurité, persistance, workflow |
| **1 — Décisions validées** | [`docs/DECISIONS.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/DECISIONS.md) | `NORMATIVE` | Décisions `DEC-001..008`, `DEC-CONF-*`, `DEC-OPEN-*`, `DEC-IMPL-*`, `DEC-MOD/SES/PRE/PRO/STO/DIR`, `DEC-KCB-*`, `DEC-INT-SEC-*` |
| **2 — PRD incrémental & Référentiel** | [`docs/ASPEN_Identity_PRD.pdf`](file:///d:/ECE/FGP/Aspen/identity-service/docs/ASPEN_Identity_PRD.pdf) | `DRAFT_FOR_REVIEW` | 36 chapitres, 20 lots (`LOT-ID-01..20`), 8 incréments (`INC-01..08`), 60 `SOC-ID`, 30 `SOC-TECH`, 60 `NR-ID` |
| **2 — Référentiel structuré** | [`docs/Referentiel.xlsx`](file:///d:/ECE/FGP/Aspen/identity-service/docs/Referentiel.xlsx) | `DRAFT_FOR_REVIEW` | 488 exigences, 470 règles de gestion, 468 critères d'acceptation, 80 lots/WP, 90 capacités, 128 items NR, 28 diagrammes, 20 annexes, 20 règles IA, 643 historiques |
| **4 — Contrats producteurs & interservices** | [`docs/contrats/security-service-openapi.json`](file:///d:/ECE/FGP/Aspen/identity-service/docs/contrats/security-service-openapi.json) | `NORMATIVE` | Contrat OpenAPI 3.1.0 réel du Security Service |
| **4 — Contrats interservices** | [`docs/contrats/security-service.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/contrats/security-service.md) | `NORMATIVE` | Contrat HTTP client Security + catalogue `PermissionCode` |
| **4 — Contrat JWT commun** | [`docs/contrats/jwt-validation-contract.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/contrats/jwt-validation-contract.md) | `CANDIDATE` (`[À VALIDER]`) | Validation JWT locale, mapping claims (`sub`, `sid`, `permissions`), cache JWKS |
| **6 — Architecture & Sécurité** | [`docs/DOCUMENTATION_architecture_spring_boot.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/DOCUMENTATION_architecture_spring_boot.md) | `NORMATIVE` | Organisation modulaire, couches, nommage |
| **6 — Sécurité générique** | [`docs/DOCUMENTATION_securite_spring_boot.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/DOCUMENTATION_securite_spring_boot.md) | `CONDITIONAL` | Partie générique uniquement (sections JWT maison/auth/Role exclues) |
| **6 — Bonnes pratiques** | [`docs/Best practices developpment.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/Best%20practices%20developpment.md) | `NORMATIVE` | Bonnes pratiques Spring Boot, REST, persistance, résilience, observabilité |
| **7 — Traçabilité & Documentation dépôt** | [`docs/INDEX.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/INDEX.md), [`docs/INDEX_INTEGRATION_SECURITY.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/INDEX_INTEGRATION_SECURITY.md), [`docs/CAHIER_DES_CHARGES.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/CAHIER_DES_CHARGES.md), [`docs/DOCUMENTATION_MICROSERVICE.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/DOCUMENTATION_MICROSERVICE.md), [`docs/RUNBOOK_LOCAL.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/RUNBOOK_LOCAL.md), [`docs/GUIDE_TEST_SWAGGER.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/GUIDE_TEST_SWAGGER.md), [`README.md`](file:///d:/ECE/FGP/Aspen/identity-service/README.md) | `INFORMATIVE` / `ACTIVE` | État réel livré des incréments I0–I11, intégrations Keycloak & Security |
| **8 — Prompt & Workflows** | [`docs/PRD_ASPEN_Identity_Service_MVP_v1.md`](file:///d:/ECE/FGP/Aspen/identity-service/docs/PRD_ASPEN_Identity_Service_MVP_v1.md), `docs/workflow_*.markdown`, `docs/New module.md` | `ACTIVE` / `HISTORICAL` | Consignes de cadrage et Master Prompt courant |

---

## 3. Contrôle de volumes (Référentiel vs Extraction)

| Onglet `Referentiel.xlsx` | Volume attendu (Prompt §6 / PDF) | Volume extrait exact |
|---|---|---|
| `REQUIREMENTS` | 488 | **488** (`ASP-ID-INC-01-001` → `ASP-ID-INC-20-060`) |
| `BUSINESS_RULES` | 470 | **470** (`RG-ID-INC-01-001` → `RG-ID-INC-20-060`) |
| `ACCEPTANCE_CRITERIA` | 468 | **468** (`CA-ID-INC-01-001` → `CA-ID-INC-20-060`) |
| `WORK_PACKAGES` | 80 | **80** (`WP-ID-001` → `WP-ID-080`) |
| `EXISTING_CAPABILITIES` | 90 (`60 SOC-ID + 30 SOC-TECH`) | **90** |
| `NON_REGRESSION` | 128 (`60 NR + 36 TNR + 10 QG + 12 CA + ...`) | **128** |
| `DIAGRAMS` | 28 | **28** (`DIA-ID-01` → `DIA-ID-28`) |
| `ANNEXES` | 20 | **20** (`ANN-01` → `ANN-20`) |
| `AI_RULES` | 20 | **20** (`DEV-AI-01` → `DEV-AI-20`) |
| `HISTORICAL` | — | **643** |
