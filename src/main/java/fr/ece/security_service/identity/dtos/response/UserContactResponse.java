package fr.ece.security_service.identity.dtos.response;

import fr.ece.security_service.enums.ContactType;
import java.time.Instant;
import java.util.UUID;

/** DTO de réponse pour une coordonnée complémentaire d'un utilisateur ASPEN. */
public record UserContactResponse(
    UUID id,
    ContactType contactType,
    String contactValue,
    boolean primary,
    Instant verifiedAt,
    Instant createdAt,
    Instant updatedAt) {}
