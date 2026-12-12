package fr.ece.identity_service.enums;

/**
 * Décision d'autorisation renvoyée par Security Service (contrat OpenAPI « ASPEN Security Service
 * API » v1, PRD d'intégration §6.3).
 *
 * <p>Seule la valeur littérale {@link #ALLOW} autorise la poursuite de l'opération métier ; toute
 * autre valeur ou valeur absente est traitée comme un refus (fail closed).
 */
public enum Decision {
  ALLOW,
  DENY
}
