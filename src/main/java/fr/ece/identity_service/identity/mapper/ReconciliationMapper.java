package fr.ece.identity_service.identity.mapper;

import fr.ece.identity_service.identity.dtos.response.ReconciliationDivergenceResponse;
import fr.ece.identity_service.identity.dtos.response.ReconciliationRunResponse;
import fr.ece.identity_service.identity.entities.ReconciliationDivergence;
import fr.ece.identity_service.identity.entities.ReconciliationRun;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** Mappers MapStruct du moteur de réconciliation ({@code LOT-ID-11}). */
@Mapper(componentModel = "spring")
public interface ReconciliationMapper {

  ReconciliationRunResponse toRunResponse(ReconciliationRun entity);

  @Mapping(target = "runId", source = "run.id")
  ReconciliationDivergenceResponse toDivergenceResponse(ReconciliationDivergence entity);
}
