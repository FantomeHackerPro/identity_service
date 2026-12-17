package fr.ece.identity_service.enums;

/**
 * Portée d'une demande d'autorisation adressée à Security Service.
 *
 * <p>{@code scopeId} est obligatoire pour {@link #ORGANIZATION} et {@link #PROJECT}, et interdit
 * pour {@link #PLATFORM}.
 */
public enum ScopeType {
  PLATFORM,
  ORGANIZATION,
  PROJECT
}
