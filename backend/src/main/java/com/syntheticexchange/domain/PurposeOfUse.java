package com.syntheticexchange.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Arrays;
import java.util.Locale;

/**
 * Patient-directed exchange purposes with their exact HL7 v3 ActReason codes.
 */
public enum PurposeOfUse {
    TREATMENT("TREAT", "Treatment", "Use for treatment by the receiving care team."),
    CARE_COORDINATION("COC", "Care coordination", "Use to coordinate care across participating providers."),
    PATIENT_REQUEST("PATRQT", "Patient request", "Exchange initiated at the patient's request."),
    PAYMENT("HPAYMT", "Payment", "Use for healthcare payment activities."),
    HEALTHCARE_OPERATIONS("HOPERAT", "Healthcare operations", "Use for permitted healthcare operations.");

    public static final String ACT_REASON_SYSTEM =
            "http://terminology.hl7.org/CodeSystem/v3-ActReason";

    private final String actReasonCode;
    private final String label;
    private final String description;

    PurposeOfUse(String actReasonCode, String label, String description) {
        this.actReasonCode = actReasonCode;
        this.label = label;
        this.description = description;
    }

    public String actReasonCode() {
        return actReasonCode;
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static PurposeOfUse fromJson(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.strip().toUpperCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(purpose -> purpose.name().equals(normalized))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unsupported purpose of use"));
    }

    @JsonValue
    public String apiValue() {
        return name();
    }
}
