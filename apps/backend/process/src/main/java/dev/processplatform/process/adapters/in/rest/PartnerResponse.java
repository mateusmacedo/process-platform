package dev.processplatform.process.adapters.in.rest;

import java.util.List;
import java.util.Map;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerUsage;

/**
 * O parceiro como as rotas de parceiro o devolvem.
 *
 * <p>
 * NOTE: {@code type} é {@code entity} (empresa) ou {@code role} (papel);
 * {@code description} é nula quando não há; {@code extensionElements} vem
 * vazio quando não há extensão; {@code revision} é a revisão gravada.
 * {@code usedBy} são os processos com versão publicada que cita o parceiro, por
 * nome, e só vem na leitura de um parceiro: a lista, a criação e a alteração
 * não a trazem.
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record PartnerResponse(String partnerId, String workspaceId,
    String type, String name, @Schema(nullable = true) String description,
    Map<String, Object> extensionElements, String createdAt, String updatedAt,
    long revision,
    @JsonInclude(JsonInclude.Include.NON_NULL) @Schema(
        description = "Os processos com versão publicada que cita o parceiro;"
            + " só na leitura de um parceiro") List<UsingProcess> usedBy) {

  /** O processo que usa o parceiro, com as versões publicadas que o citam. */
  public record UsingProcess(String processId, String name,
      List<Integer> versions) {
  }

  static PartnerResponse of(Partner partner) {
    return response(partner, null);
  }

  static PartnerResponse of(Partner partner, List<PartnerUsage> usages) {
    return response(partner,
        usages.stream().map(usage -> new UsingProcess(usage.process().value(),
            usage.name(), usage.versions())).toList());
  }

  private static PartnerResponse response(Partner partner,
      List<UsingProcess> usedBy) {
    return new PartnerResponse(partner.id().value(),
        partner.workspace().value(), partner.type().value(), partner.name(),
        partner.description(), partner.extensions().values(),
        partner.createdAt().toString(), partner.updatedAt().toString(),
        partner.revision(), usedBy);
  }
}
