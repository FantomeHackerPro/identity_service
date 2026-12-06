package fr.ece.identity_service.professional.dtos.response;

import java.util.UUID;

/** Élément du catalogue des langues (`PRO-008`). */
public record LanguageCatalogResponse(UUID id, String isoCode, String name) {}
