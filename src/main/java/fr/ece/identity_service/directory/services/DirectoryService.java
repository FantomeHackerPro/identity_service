package fr.ece.identity_service.directory.services;

import fr.ece.identity_service.configs.web.PageResponse;
import fr.ece.identity_service.directory.dtos.request.DirectorySearchCriteria;
import fr.ece.identity_service.directory.dtos.response.DirectoryProfessionalProfileResponse;
import fr.ece.identity_service.directory.dtos.response.DirectoryUserProfileResponse;
import fr.ece.identity_service.directory.dtos.response.DirectoryUserSummaryResponse;
import java.util.UUID;

/** Contrat métier du module {@code directory} (`DIR-001`..`DIR-015`). */
public interface DirectoryService {

  PageResponse<DirectoryUserSummaryResponse> searchUsers(
      String requesterSubject, DirectorySearchCriteria criteria, String correlationId);

  DirectoryUserProfileResponse getUserProfile(
      String requesterSubject,
      UUID targetUserId,
      UUID organizationId,
      UUID projectId,
      String correlationId);

  DirectoryProfessionalProfileResponse getUserProfessionalProfile(
      String requesterSubject,
      UUID targetUserId,
      UUID organizationId,
      UUID projectId,
      String correlationId);
}
