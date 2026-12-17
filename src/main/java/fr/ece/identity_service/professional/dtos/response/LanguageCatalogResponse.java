package fr.ece.identity_service.professional.dtos.response;

import java.util.UUID;

/** Élément du catalogue des langues. */
public record LanguageCatalogResponse(UUID id, String isoCode, String name) {}
