package com.syntheticexchange.service;

import com.syntheticexchange.domain.AuditOutcome;
import com.syntheticexchange.domain.AuditRecordEntity;
import com.syntheticexchange.domain.PurposeOfUse;
import com.syntheticexchange.dto.fhir.AuditActorDto;
import com.syntheticexchange.dto.fhir.AuditChainVerificationDto;
import com.syntheticexchange.dto.fhir.AuditRecordDto;
import com.syntheticexchange.repository.AuditRecordRepository;
import org.hl7.fhir.r4.model.AuditEvent;
import org.hl7.fhir.r4.model.CodeableConcept;
import org.hl7.fhir.r4.model.Coding;
import org.hl7.fhir.r4.model.Identifier;
import org.hl7.fhir.r4.model.Narrative;
import org.hl7.fhir.r4.model.Reference;
import org.hl7.fhir.utilities.xhtml.NodeType;
import org.hl7.fhir.utilities.xhtml.XhtmlNode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Pattern;

@Service
public class AuditService {
    private static final String PRODUCT_DISPLAY_NAME = "Consent-Aware FHIR Exchange Prototype";
    private static final int MAX_DETAIL_LENGTH = 2_000;
    private static final String AUDIT_HASH_VERSION = "synthetic-exchange-audit-v1";
    private static final String TRANSFER_IDENTIFIER_SYSTEM =
            "https://synthetic.example/identifiers/transfer";
    private static final String CONSENT_IDENTIFIER_SYSTEM =
            "https://synthetic.example/identifiers/consent";
    private static final String APPLICATION_TARGET_IDENTIFIER_BASE =
            "https://synthetic.example/identifiers/application-target/";
    private static final String APPLICATION_USER_IDENTIFIER_SYSTEM =
            "https://synthetic.example/identifiers/application-user";
    private static final String SOFTWARE_IDENTIFIER_SYSTEM =
            "https://synthetic.example/identifiers/software";
    private static final Pattern CONTROL_CHARACTERS = Pattern.compile("[\\p{Cntrl}&&[^\\t]]");
    private static final Pattern BEARER_TOKEN = Pattern.compile(
            "(?i)\\bBearer\\s+[A-Za-z0-9._~+/-]+=*"
    );
    private static final Pattern SENSITIVE_ASSIGNMENT = Pattern.compile(
            "(?i)([\\\"']?(?:password|token|authorization|secret|private[_-]?key|"
                    + "master[_-]?key|ciphertext|wrapped[_-]?key|signature)[\\\"']?\\s*[:=]\\s*)"
                    + "([\\\"'][^\\\"']*[\\\"']|[^\\s,;}]+)"
    );

    private final AuditRecordRepository auditRepository;
    private final FhirService fhirService;
    private final TransactionTemplate appendTransaction;
    private final ReentrantLock appendLock = new ReentrantLock(true);

    public AuditService(
            AuditRecordRepository auditRepository,
            FhirService fhirService,
            PlatformTransactionManager transactionManager
    ) {
        this.auditRepository = auditRepository;
        this.fhirService = fhirService;
        this.appendTransaction = new TransactionTemplate(transactionManager);
        this.appendTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public AuditRecordDto record(
            String correlationId,
            String eventType,
            AuditActorDto actor,
            String targetType,
            String targetId,
            AuditOutcome outcome,
            String detail
    ) {
        return record(correlationId, eventType, actor, targetType, targetId,
                outcome, detail, null, null);
    }

    public AuditRecordDto record(
            String correlationId,
            String eventType,
            AuditActorDto actor,
            String targetType,
            String targetId,
            AuditOutcome outcome,
            String detail,
            PurposeOfUse purpose,
            String consentId
    ) {
        requireText(correlationId, "correlationId");
        requireText(eventType, "eventType");
        requireText(targetType, "targetType");
        requireText(targetId, "targetId");
        Objects.requireNonNull(outcome, "outcome is required");

        AuditActorDto safeActor = actor == null ? AuditActorDto.system(null) : actor;
        String safeDetail = sanitizeDetail(detail);
        appendLock.lock();
        try {
            return Objects.requireNonNull(appendTransaction.execute(status -> append(
                    truncate(correlationId.trim(), 128),
                    truncate(eventType.trim(), 80),
                    sanitizeActor(safeActor),
                    truncate(targetType.trim(), 80),
                    truncate(targetId.trim(), 128),
                    outcome,
                    safeDetail,
                    purpose,
                    nullableTrim(consentId, 64)
            )));
        } finally {
            appendLock.unlock();
        }
    }

    @Transactional(readOnly = true)
    public List<AuditRecordDto> listAll() {
        return auditRepository.findAllByOrderBySequenceAsc().stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AuditRecordDto> listByCorrelation(String correlationId) {
        requireText(correlationId, "correlationId");
        return auditRepository.findByCorrelationIdOrderBySequenceAsc(correlationId).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public AuditChainVerificationDto verifyChain() {
        appendLock.lock();
        try {
            List<AuditRecordEntity> records = auditRepository.findAllByOrderBySequenceAsc();
            String expectedPreviousHash = null;
            long checked = 0;
            for (AuditRecordEntity record : records) {
                if (!Objects.equals(expectedPreviousHash, record.getPreviousHash())) {
                    return invalidChain(checked, record.getSequence(),
                            "Previous audit hash does not match the chain.");
                }
                String calculatedHash = calculateHash(record);
                if (!constantTimeEquals(calculatedHash, record.getRecordHash())) {
                    return invalidChain(checked, record.getSequence(),
                            "Audit record content does not match its hash.");
                }
                expectedPreviousHash = record.getRecordHash();
                checked++;
            }
            return new AuditChainVerificationDto(true, checked, null,
                    "Audit hash chain is valid.");
        } finally {
            appendLock.unlock();
        }
    }

    public String sanitizeDetail(String detail) {
        if (detail == null || detail.isBlank()) {
            return null;
        }
        String sanitized = CONTROL_CHARACTERS.matcher(detail).replaceAll(" ");
        if (sanitized.length() > 200
                && sanitized.matches("(?s).*\\\"resourceType\\\"\\s*:\\s*\\\"(?:Bundle|Patient|Encounter|Observation).*")) {
            return "FHIR payload omitted from audit detail";
        }
        sanitized = BEARER_TOKEN.matcher(sanitized).replaceAll("Bearer [REDACTED]");
        sanitized = SENSITIVE_ASSIGNMENT.matcher(sanitized).replaceAll("$1[REDACTED]");
        sanitized = sanitized.replaceAll("\\s+", " ").trim();
        return truncate(sanitized, MAX_DETAIL_LENGTH);
    }

    private AuditRecordDto append(
            String correlationId,
            String eventType,
            AuditActorDto actor,
            String targetType,
            String targetId,
            AuditOutcome outcome,
            String detail,
            PurposeOfUse purpose,
            String consentId
    ) {
        // PostgreSQL stores timestamp-with-time-zone values at microsecond precision. Hash the
        // same normalized value that will be read back so verification is stable after reload.
        Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        String previousHash = auditRepository.findTopByOrderBySequenceDesc()
                .map(AuditRecordEntity::getRecordHash)
                .orElse(null);

        AuditRecordEntity record = new AuditRecordEntity();
        record.setCorrelationId(correlationId);
        record.setEventType(eventType);
        record.setActorUserId(actor.userId());
        record.setActorEmail(actor.email());
        record.setActorRole(actor.role());
        record.setActorOrganizationId(actor.organizationId());
        record.setTargetType(targetType);
        record.setTargetId(targetId);
        record.setOutcome(outcome);
        record.setDetail(detail);
        record.setCreatedAt(createdAt);
        record.setPreviousHash(previousHash);
        record.setFhirAuditEventJson(createFhirAuditEventJson(record, purpose, consentId));
        record.setRecordHash(calculateHash(record));
        return toDto(auditRepository.saveAndFlush(record));
    }

    private String createFhirAuditEventJson(
            AuditRecordEntity record,
            PurposeOfUse purpose,
            String consentId
    ) {
        AuditEvent event = new AuditEvent();
        event.setId("audit-" + UUID.randomUUID());
        event.setType(new Coding(
                "http://terminology.hl7.org/CodeSystem/audit-event-type",
                "rest",
                "RESTful Operation"
        ));
        event.setAction(toFhirAction(record.getEventType()));
        event.setRecorded(Date.from(record.getCreatedAt()));
        event.setOutcome(toFhirOutcome(record.getOutcome()));
        if (record.getDetail() != null) {
            event.setOutcomeDesc(record.getDetail());
        }

        AuditEvent.AuditEventAgentComponent agent = event.addAgent();
        agent.setRequestor(true);
        agent.addRole(auditAgentRole(record.getActorRole()));
        agent.setWho(auditActorReference(record));
        if (purpose != null) {
            agent.addPurposeOfUse(new CodeableConcept().addCoding(new Coding(
                    PurposeOfUse.ACT_REASON_SYSTEM,
                    purpose.actReasonCode(),
                    purpose.label()
            )));
        }

        Reference sourceObserver = record.getActorOrganizationId() == null
                ? new Reference().setIdentifier(new Identifier()
                        .setSystem(SOFTWARE_IDENTIFIER_SYSTEM)
                        .setValue("consent-aware-fhir-exchange-prototype"))
                        .setDisplay(PRODUCT_DISPLAY_NAME)
                : new Reference("Organization/" + record.getActorOrganizationId())
                        .setDisplay("Synthetic exchange organization");
        event.getSource()
                .setObserver(sourceObserver)
                .setSite(PRODUCT_DISPLAY_NAME);

        AuditEvent.AuditEventEntityComponent entity = event.addEntity();
        entity.setWhat(new Reference().setIdentifier(new Identifier()
                .setSystem(targetIdentifierSystem(record.getTargetType()))
                .setValue(record.getTargetId()))
                .setDisplay(record.getTargetType() + " " + record.getTargetId()));
        entity.setName(record.getEventType());
        if (record.getDetail() != null) {
            entity.setDescription(record.getDetail());
        }
        if (consentId != null) {
            AuditEvent.AuditEventEntityComponent consentEntity = event.addEntity();
            consentEntity.setWhat(new Reference().setIdentifier(new Identifier()
                            .setSystem(CONSENT_IDENTIFIER_SYSTEM)
                            .setValue(consentId))
                    .setDisplay("Patient-directed exchange consent"));
            consentEntity.setName("Consent evidence");
        }
        setNarrative(event, "Synthetic audit event " + record.getEventType()
                + " with outcome " + record.getOutcome().name() + ".");
        return fhirService.encodeResource(event);
    }

    private Reference auditActorReference(AuditRecordEntity record) {
        String display = fallback(record.getActorEmail(), PRODUCT_DISPLAY_NAME + " System");
        return new Reference().setIdentifier(new Identifier()
                .setSystem(APPLICATION_USER_IDENTIFIER_SYSTEM)
                .setValue(fallback(record.getActorUserId(), "system")))
                .setDisplay(display);
    }

    private String targetIdentifierSystem(String targetType) {
        if ("Transfer".equalsIgnoreCase(targetType)) {
            return TRANSFER_IDENTIFIER_SYSTEM;
        }
        return APPLICATION_TARGET_IDENTIFIER_BASE
                + targetType.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9-]", "-");
    }

    private AuditEvent.AuditEventAction toFhirAction(String eventType) {
        if (eventType == null) {
            return AuditEvent.AuditEventAction.E;
        }
        return switch (eventType) {
            case "TRANSFER_REQUESTED" -> AuditEvent.AuditEventAction.C;
            case "VIEWED", "DOWNLOADED", "DECRYPTED" -> AuditEvent.AuditEventAction.R;
            case "CONSENT_APPROVED", "CONSENT_DENIED", "CONSENT_REVOKED" ->
                    AuditEvent.AuditEventAction.U;
            default -> AuditEvent.AuditEventAction.E;
        };
    }

    private String auditRoleDisplay(String role) {
        return switch (fallback(role, "SYSTEM").toUpperCase(java.util.Locale.ROOT)) {
            case "FACILITY_USER" -> "Facility user";
            case "PATIENT" -> "Patient";
            case "SYSTEM_AUDITOR" -> "System auditor";
            default -> "System";
        };
    }

    private CodeableConcept auditAgentRole(String role) {
        String normalizedRole = fallback(role, "SYSTEM").toUpperCase(java.util.Locale.ROOT);
        String roleCode = switch (normalizedRole) {
            case "FACILITY_USER" -> "PROV";
            case "PATIENT" -> "PAT";
            default -> "ASSIGNED";
        };
        return new CodeableConcept().addCoding(new Coding(
                "http://terminology.hl7.org/CodeSystem/v3-RoleClass",
                roleCode,
                auditRoleDisplay(role)
        )).setText(auditRoleDisplay(role));
    }

    private void setNarrative(AuditEvent event, String summary) {
        XhtmlNode div = new XhtmlNode(NodeType.Element, "div")
                .setAttribute("xmlns", "http://www.w3.org/1999/xhtml");
        div.addText(summary);
        event.setText(new Narrative()
                .setStatus(Narrative.NarrativeStatus.GENERATED)
                .setDiv(div));
    }

    private AuditEvent.AuditEventOutcome toFhirOutcome(AuditOutcome outcome) {
        return switch (outcome) {
            case SUCCESS -> AuditEvent.AuditEventOutcome._0;
            case DENIED -> AuditEvent.AuditEventOutcome._4;
            case FAILURE -> AuditEvent.AuditEventOutcome._8;
            case TAMPERED -> AuditEvent.AuditEventOutcome._12;
        };
    }

    private String calculateHash(AuditRecordEntity record) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(bytes)) {
                writeField(output, AUDIT_HASH_VERSION);
                writeField(output, record.getPreviousHash());
                writeField(output, record.getCorrelationId());
                writeField(output, record.getEventType());
                writeField(output, record.getActorUserId());
                writeField(output, record.getActorEmail());
                writeField(output, record.getActorRole());
                writeField(output, record.getActorOrganizationId());
                writeField(output, record.getTargetType());
                writeField(output, record.getTargetId());
                writeField(output, record.getOutcome() == null ? null : record.getOutcome().name());
                writeField(output, record.getDetail());
                writeField(output, record.getFhirAuditEventJson());
                writeField(output, record.getCreatedAt() == null ? null : record.getCreatedAt().toString());
            }
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray())
            );
        } catch (IOException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Audit hash calculation failed", exception);
        }
    }

    private void writeField(DataOutputStream output, String value) throws IOException {
        if (value == null) {
            output.writeInt(-1);
            return;
        }
        byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
        output.writeInt(encoded.length);
        output.write(encoded);
    }

    private AuditActorDto sanitizeActor(AuditActorDto actor) {
        return new AuditActorDto(
                nullableTrim(actor.userId(), 64),
                nullableTrim(actor.email(), 254),
                nullableTrim(actor.role(), 32),
                nullableTrim(actor.organizationId(), 64)
        );
    }

    private AuditRecordDto toDto(AuditRecordEntity entity) {
        return new AuditRecordDto(
                entity.getSequence(),
                entity.getCorrelationId(),
                entity.getEventType(),
                new AuditActorDto(
                        entity.getActorUserId(),
                        entity.getActorEmail(),
                        entity.getActorRole(),
                        entity.getActorOrganizationId()
                ),
                entity.getTargetType(),
                entity.getTargetId(),
                entity.getOutcome(),
                entity.getDetail(),
                entity.getFhirAuditEventJson(),
                entity.getPreviousHash(),
                entity.getRecordHash(),
                entity.getCreatedAt()
        );
    }

    private AuditChainVerificationDto invalidChain(long checked, Long sequence, String message) {
        return new AuditChainVerificationDto(false, checked, sequence, message);
    }

    private boolean constantTimeEquals(String left, String right) {
        if (left == null || right == null) {
            return left == null && right == null;
        }
        return MessageDigest.isEqual(
                left.getBytes(StandardCharsets.US_ASCII),
                right.getBytes(StandardCharsets.US_ASCII)
        );
    }

    private String nullableTrim(String value, int length) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return truncate(value.trim(), length);
    }

    private String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private String fallback(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
    }
}
