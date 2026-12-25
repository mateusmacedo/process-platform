package dev.processplatform.process.core.application.service;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PartnerType;
import dev.processplatform.process.core.domain.model.WorkspaceGrants;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Partners;
import io.smallrye.mutiny.Uni;

/**
 * Quem lê os parceiros, o tipo pelo código e a leitura de um parceiro do
 * workspace, que recusa com {@code not_found} o de outro workspace: ele não
 * existe para quem pede (ADR 0033).
 */
final class PartnerLookup {

  static final String MISSING = "Parceiro não encontrado.";

  private PartnerLookup() {
  }

  /**
   * Lê os parceiros quem lê as conexões: quem desenha processos
   * ({@code processes:read}) e quem administra o workspace. Os outros recebem
   * {@code forbidden}.
   */
  static void requireReader(WorkspaceGrants granted) {
    ConnectionLookup.requireReader(granted);
  }

  /** Recusa com {@code invalid_input} o código que não é de um tipo. */
  static PartnerType requireType(String code) {
    return PartnerType.of(code).orElseThrow(() -> ProcessError
        .invalidInput("O tipo do parceiro é entity ou role."));
  }

  static Uni<Partner> require(Partners partners, WorkspaceId workspace,
      PartnerId id) {
    return partners.find(workspace, id).onItem().ifNull()
        .failWith(() -> ProcessError.notFound(MISSING));
  }
}
