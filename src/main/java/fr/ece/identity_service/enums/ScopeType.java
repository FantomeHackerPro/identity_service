package fr.ece.identity_service.enums;

/**
 * Portée d'une demande d'autorisation adressée à Security Service (PRD d'intégration §6.2).
 *
 * <p>{@code scopeId} est obligatoire pour {@link #ORGANIZATION} et {@link #PROJECT}, et interdit
 * pour {@link #PLATFORM}.
 */
public enum ScopeType {
  PLATFORM,
  ORGANIZATION,
  PROJECT
}
