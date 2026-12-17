package fr.ece.identity_service.configs.web;

import java.util.List;
import org.springframework.data.domain.Page;

/** Enveloppe de pagination bornée côté serveur. */
public record PageResponse<T>(
    List<T> content, int page, int size, long totalElements, int totalPages) {

  public static <T> PageResponse<T> from(Page<T> springPage) {
    return new PageResponse<>(
        springPage.getContent(),
        springPage.getNumber(),
        springPage.getSize(),
        springPage.getTotalElements(),
        springPage.getTotalPages());
  }
}
