package dev.processplatform.process.core.application.service;

import java.util.Objects;

import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.port.out.CommandReceipts;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.Partners;
import io.smallrye.mutiny.Uni;

/**
 * Tira o parceiro do workspace, sobre a revisão que quem pede leu. O parceiro
 * que alguma versão publicada cita não sai ({@code partner_in_use}), e a recusa
 * diz em quais processos (ADR 0059).
 *
 * <p>
 * NOTE: quem confere o uso é a própria gravação; os processos são lidos depois
 * da recusa, só para dizê-los.
 */
public final class RemovePartner {

  /** NOTE: {@code expected} é a revisão que quem pede leu ({@code If-Match}). */
  public record Command(WorkspaceId workspace, PartnerId partner,
      long expected,
      CommandKey key) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(partner, "partner");
    }
  }

  private final Grants grants;
  private final CommandReceipts receipts;
  private final Partners partners;
  private final Definitions definitions;

  public RemovePartner(Grants grants, Partners partners,
      Definitions definitions,
      CommandReceipts receipts) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.partners = Objects.requireNonNull(partners, "partners");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Void> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> KeyedCommand
            .of(receipts, command.workspace(), granted.person(), command.key())
            .run(stored -> Uni.createFrom().voidItem(),
                context -> remove(command, context)));
  }

  private Uni<Void> remove(Command command, CommandContext context) {
    return PartnerLookup
        .require(partners, command.workspace(), command.partner())
        .invoke(read -> read.requireRevision(command.expected()))
        .flatMap(read -> partners.remove(read, context))
        .onFailure(RemovePartner::isInUse)
        .recoverWithUni(() -> refuseWithTheProcesses(command));
  }

  private static boolean isInUse(Throwable failure) {
    return failure instanceof ProcessError error
        && error.code() == ProcessError.Code.PARTNER_IN_USE;
  }

  private Uni<Void> refuseWithTheProcesses(Command command) {
    return PartnerUsages
        .of(partners, definitions, command.workspace(), command.partner())
        .flatMap(usages -> Uni.createFrom()
            .<Void>failure(PartnerUsages.refusal(usages)));
  }
}
