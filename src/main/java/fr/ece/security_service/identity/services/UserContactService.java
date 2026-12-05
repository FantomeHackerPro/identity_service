package fr.ece.security_service.identity.services;

import fr.ece.security_service.identity.dtos.request.UserContactCreateRequest;
import fr.ece.security_service.identity.dtos.response.UserContactResponse;
import java.util.List;
import java.util.UUID;

/** Contrat métier de gestion des coordonnées complémentaires ({@code user_contact}). */
public interface UserContactService {

  List<UserContactResponse> listByKeycloakSubject(String keycloakSubject);

  UserContactResponse addByKeycloakSubject(
      String keycloakSubject, UserContactCreateRequest request);

  void deleteByKeycloakSubject(String keycloakSubject, UUID contactId);
}
