package fr.ece.identity_service.configs.web;

/** Politique d'interprétation des échecs d'un appel sortant (retry autorisé + mapping final). */
public interface OutboundFailurePolicy {

  /** Indique si l'échec est transitoire et compatible avec une nouvelle tentative bornée. */
  boolean isRetryable(Throwable failure);

  /** Convertit l'échec final en exception métier/technique exposée au caller. */
  RuntimeException mapFailure(Throwable failure);
}
