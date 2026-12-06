package fr.ece.identity_service.account.mapper;

import fr.ece.identity_service.account.dtos.response.AccountOperationResponse;
import fr.ece.identity_service.account.entities.AccountOperation;
import org.mapstruct.Mapper;

/** Mapper MapStruct pour les conversions de {@link AccountOperation}. */
@Mapper(componentModel = "spring")
public interface AccountOperationMapper {

  AccountOperationResponse toResponse(AccountOperation entity);
}
