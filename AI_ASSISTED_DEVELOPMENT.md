# AI-Assisted Development

I used AI-assisted software-engineering tools as implementation aids while developing the Consent-Aware FHIR Exchange Prototype.

The design of this system originates in my 2024 Western Illinois University graduate project, Secure Data Integration Pipeline Using Fast Healthcare Interoperability Resources (FHIR) Standards, approved by my faculty committee in August 2024 and documented in ACADEMIC_ORIGIN.md. The architecture, consent model, and authorization approach implemented here follow that earlier technical direction.

I established the project requirements, architecture, consent and authorization model, technical constraints, validation strategy, and release scope. The domain and standards decisions in this release are mine, including: modeling consent as independent dimensions (patient, requester, recipient, purpose of use, permitted actions, FHIR resource scope, clinical-data period, consent-effective period, expiration, and status) rather than as a single grant; mapping the five supported purposes to their exact HL7 ActReason codes; binding authorization to the authenticated organization at both delivery and access, and distinguishing revoked, expired, and denied consent from organization mismatch and from scope failure as separately audited denial outcomes; selecting the negative paths the test suite must cover; and defining the scope exclusions documented in SECURITY.md, including minors, delegated and surrogate consent, break-glass access, jurisdiction-specific adjudication, and sensitivity segmentation.

AI-assisted tools supported code drafting, refactoring, test development, documentation, and user-interface iteration against those specifications. I reviewed, revised, selected, integrated, tested, and approved the resulting work.

I remain the project designer, project lead, maintainer, and accountable decision-maker for this release. AI-assisted tools are not represented as independent authors, owners, inventors, or accountable maintainers.

**Femi Oke**  
Project Designer and Maintainer  
August 2026
