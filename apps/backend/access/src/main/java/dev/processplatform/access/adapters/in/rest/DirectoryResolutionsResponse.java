package dev.processplatform.access.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.access.core.domain.model.DirectoryResolution;

/** Uma resposta por referência, na ordem do pedido. */
public record DirectoryResolutionsResponse(
    List<DirectoryResolutionResponse> resolutions) {

  static DirectoryResolutionsResponse of(
      List<DirectoryResolution> resolutions) {
    return new DirectoryResolutionsResponse(resolutions.stream()
        .map(DirectoryResolutionResponse::of).toList());
  }

  /** O que uma referência achou: só ids, nunca nome nem e-mail. */
  public record DirectoryResolutionResponse(
      @Schema(description = "O tipo dos ids. É person quando a referência"
          + " cita uma pessoa ou tem recorte pela unidade") String kind,
      List<String> ids,
      @Schema(description = "O que faltou: unknown_reference (algum valor não"
          + " existe no workspace) ou no_member (não sobrou ninguém). Vazio"
          + " quando tudo foi achado",
          nullable = true) String gap) {

    static DirectoryResolutionResponse of(DirectoryResolution resolution) {
      DirectoryResolution.Gap gap = resolution.gap();
      return new DirectoryResolutionResponse(resolution.kind().code(),
          resolution.ids(), gap == null ? null : gap.code());
    }
  }
}
