# Academic Origin and Project Continuity

## Continuity with Prior Work

The current Consent-Aware FHIR Exchange Prototype represents continued development of the same healthcare-data interoperability project direction that I formally advanced through my 2024 CS 599 graduate project at Western Illinois University, titled *Secure Data Integration Pipeline Using Fast Healthcare Interoperability Resources (FHIR) Standards*.

The contemporaneous 2024 proposal identified fragmented patient data, data-security and privacy concerns, inefficient data-sharing processes, limited patient control, and interoperability barriers. It proposed a secure, patient-controlled FHIR data-integration pipeline for information exchange between healthcare facilities.

The project plan included requirements gathering for secure data sharing and patient consent, system architecture, encryption protocols, patient-authorization workflows, FHIR implementation, consent-management functionality, and testing and validation. Faculty correspondence and program records document the development, approval, and registration of the project through the Western Illinois University CS 599 process in 2024.

The current synthetic-data implementation advances that same technical direction through bounded patient-directed consent, organization-aware authorization, FHIR R4 Bundle generation and validation, protected package handling, FHIR AuditEvent and Provenance evidence, explicit negative authorization and integrity-rejection paths, and reproducible technical-validation materials.

A privacy-redacted copy of the 2024 proposal is included at [`docs/academic-origin/CS599_Project_Proposal_Redacted.pdf`](docs/academic-origin/CS599_Project_Proposal_Redacted.pdf). The current release contents are inventoried in [`SOURCE_MANIFEST.json`](SOURCE_MANIFEST.json).

## 2024 Academic Foundation

The contemporaneous record documents the following progression:

- In July 2024, I began developing a project focused on a secure data-integration pipeline using FHIR for the U.S. healthcare sector.
- The project addressed fragmented patient data, security and privacy risks, inefficient information sharing, limited patient control, and interoperability barriers.
- The formal CS 599 proposal defined a secure, patient-controlled exchange pipeline between healthcare facilities.
- The proposed work included requirements research, architecture, encryption and authorization workflows, implementation, consent management, testing, validation, documentation, and presentation.
- The project proposal and committee materials proceeded through the Western Illinois University approval process in August 2024, and the project was approved for CS 599.

## Progression into the Current Reference Implementation

| 2024 academic objective | Current implementation progression |
| --- | --- |
| Secure FHIR-based exchange between healthcare facilities | HAPI FHIR R4 Bundle generation, validation, protected delivery, and recipient access |
| Patient control over information sharing | Bounded consent review with approval, denial, revocation, expiration, purpose, actions, resource scope, and date constraints |
| Security and privacy controls | Authenticated identities, organization-aware authorization, protected package handling, integrity verification, and explicit blocked paths |
| Interoperability architecture | Spring Boot, HAPI FHIR R4, React, PostgreSQL, and repeatable API workflows |
| Accountability and traceability | FHIR AuditEvent and Provenance records with correlated workflow evidence |
| Testing and validation | Backend integration tests, frontend tests, live workflow verification, Playwright evidence capture, and documented technical boundaries |

The current prototype is a later, bounded, synthetic-data implementation of the same underlying problem area and technical direction documented in the 2024 academic record.

## Evidence Boundary

The public Git repository for this distribution begins in August 2026. It does not reconstruct, backdate, or claim to contain the Git development history of the 2024 academic project.

The contemporaneous records establish the project's academic origin, problem framing, objectives, and intended technical direction. They do **not** mean that every source file in the August 2026 public release existed in 2024, and they are not offered as a substitute for Git commit history.

The current implementation is documented by the source tree, validation records, and [`SOURCE_MANIFEST.json`](SOURCE_MANIFEST.json). The treatment of public and privately retained academic records is described in [`docs/academic-origin/README.md`](docs/academic-origin/README.md).
