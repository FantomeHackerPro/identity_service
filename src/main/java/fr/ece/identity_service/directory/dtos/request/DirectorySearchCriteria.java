package fr.ece.identity_service.directory.dtos.request;

import fr.ece.identity_service.enums.AvailabilityStatus;
import java.util.List;
import java.util.UUID;

/** Critères contrôlés de recherche multi-critères dans l'annuaire (`DIR-001`..`DIR-013`). */
public record DirectorySearchCriteria(
    String q,
    String email,
    List<String> skills,
    List<String> languages,
    String certification,
    String education,
    AvailabilityStatus availability,
    UUID organizationId,
    UUID projectId,
    boolean includeInactive,
    int page,
    int size,
    String sort) {}
