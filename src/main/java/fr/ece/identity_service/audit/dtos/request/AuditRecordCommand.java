package fr.ece.identity_service.audit.dtos.request;

import fr.ece.identity_service.enums.AuditActorType;
import java.util.Map;

/** Commande d'enregistrement d'une entrée d'audit métier. */
public record AuditRecordCommand(
    String actorId,
    AuditActorType actorType,
    String action,
    String targetType,
    String targetId,
    String reason,
    Map<String, Object> beforeData,
    Map<String, Object> afterData,
    String correlationId) {}
