package com.syntheticexchange.dto;

public record ReadinessResponse(
        double completeness,
        double codingCoverage,
        double provenanceCompleteness,
        double consentEligibility,
        double validationRate,
        double validFhirBundleRate,
        double activeConsentCoverage,
        double auditEventCompleteness,
        double integrityVerificationRate,
        long blockedRequestCount,
        int supportedResourceTypeCount,
        long visibleTransferCount,
        long completeTransferCount,
        long codedTransferCount,
        long validationEvidenceCount,
        long validBundleEvidenceCount,
        long integrityVerificationAttemptCount,
        long activeConsentCount,
        long eligibleConsentRequestCount,
        long successfulValidationCount,
        long completedValidationCount,
        long completeProvenanceCount,
        long eligibleProvenanceCount,
        long completeAuditTrailCount,
        long eligibleExchangeCount,
        long verifiedPackageCount,
        int syntheticGeneratedResourceTypeCount,
        int additionalValidatedResourceTypeCount,
        int validatorHandledResourceTypeCount
) {
}
