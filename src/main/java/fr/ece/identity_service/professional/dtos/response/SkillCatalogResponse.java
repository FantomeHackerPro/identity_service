package fr.ece.identity_service.professional.dtos.response;

import java.util.UUID;

/** Élément du catalogue des compétences. */
public record SkillCatalogResponse(
    UUID id, String code, String name, String category, boolean custom) {}
