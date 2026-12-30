package dev.processplatform.process.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.port.out.CommandReceipts;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerChanges;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.Partners;
import io.smallrye.mutiny.Uni;

/**
 * Altera o parceiro do workspace, sobre a revisão que quem pede leu. O tipo não
 * muda: a empresa não vira papel.
 */
public final class ChangePartner {

  private static final String TYPE_IS_FIXED = "O tipo do parceiro não muda.";

  /**
   * NOTE: {@code type}, quando vem, precisa ser o do parceiro.
   * {@code expected} é a revisão que quem pede leu ({@code If-Match}).
   */
  public record Command(WorkspaceId workspace, PartnerId partner, String type,
      PartnerChanges changes, long expected,
      CommandKey key) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(partner, "partner");
      Objects.requireNonNull(changes, "changes");
    }
  }

  private final Grants grants;
  private final CommandReceipts receipts;
  private final Partners partners;
  private final Clock clock;

  public ChangePartner(Grants grants, Partners partners, Clock clock,
      CommandReceipts receipts) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.partners = Objects.requireNonNull(partners, "partners");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Partner> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> KeyedCommand
            .of(receipts, command.workspace(), granted.person(), command.key())
            .run(stored -> Uni.createFrom().item(stored.result(Partner.class)),
                context -> PartnerLookup
                    .require(partners, command.workspace(), command.partner())
                    .invoke(read -> read.requireRevision(command.expected()))
                    .flatMap(read -> save(read, command, context))));
  }

  private Uni<Partner> save(Partner read, Command command,
      CommandContext context) {
    requireSameType(read, command.type());
    Partner changed = read.change(command.changes(), clock.instant());
    if (changed == read) {
      return receipts.save(read.workspace(), context, read).replaceWith(read);
    }
    return partners.replace(read, changed, context).replaceWith(changed);
  }

  private static void requireSameType(Partner read, String type) {
    if (type != null && !type.equals(read.type().value())) {
      throw ProcessError.invalidInput(TYPE_IS_FIXED);
    }
  }
}
