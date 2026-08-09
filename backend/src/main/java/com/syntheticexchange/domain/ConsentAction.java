package com.syntheticexchange.domain;

/** Actions the patient permits in the current transfer workflow. */
public enum ConsentAction {
    DISCLOSE("disclose", "Disclose", "Permit the requester to disclose the approved data to the recipient."),
    ACCESS("access", "Access", "Permit the recipient to access the delivered data while consent is active.");

    public static final String FHIR_SYSTEM =
            "http://terminology.hl7.org/CodeSystem/consentaction";

    private final String fhirCode;
    private final String label;
    private final String description;

    ConsentAction(String fhirCode, String label, String description) {
        this.fhirCode = fhirCode;
        this.label = label;
        this.description = description;
    }

    public String fhirCode() {
        return fhirCode;
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }
}
