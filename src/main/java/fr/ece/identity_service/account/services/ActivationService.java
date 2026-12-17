package fr.ece.identity_service.account.services;

import fr.ece.identity_service.identity.dtos.response.UserIdentityResponse;
import java.util.UUID;

/**
 * Contrat du parcours d'activation des comptes ({@code ASP-ID-INC-07-011..015}) : envoi et renvoi
 * sécurisé du lien d'activation combiné (vérification email + initialisation du mot de passe).
 */
public interface ActivationService {

  /**
   * Renvoie de façon sécurisée le lien d'activation d'une identité encore {@code
   * PENDING_VERIFICATION} : lien combiné {@code VERIFY_EMAIL} + {@code UPDATE_PASSWORD} avec durée
   * de validité bornée, protection anti-abus (cooldown) et traçabilité. N'entraîne jamais de
   * doublon d'identité.
   */
  UserIdentityResponse resendActivation(UUID identityId, String actorSubject, String correlationId);
}
