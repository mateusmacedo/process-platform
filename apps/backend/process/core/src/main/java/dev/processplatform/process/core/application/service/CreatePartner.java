package dev.processplatform.process.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerExtensions;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.CommandReceipts;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.Partners;
import io.smallrye.mutiny.Uni;

/** Cadastra no workspace uma empresa ou um papel. */
public final class CreatePartner {

  /** NOTE: {@code description} nula falta. */
  public record Command(WorkspaceId workspace, String type, String name,
      String description, PartnerExtensions extensions,
      CommandKey key) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(extensions, "extensions");
    }
  }

  private final Grants grants;
  private final CommandReceipts receipts;
  private final Partners partners;
  private final Clock clock;
  private final Supplier<PartnerId> newId;

  public CreatePartner(Grants grants, Partners partners, Clock clock,
      Supplier<PartnerId> newId,
      CommandReceipts receipts) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.partners = Objects.requireNonNull(partners, "partners");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.newId = Objects.requireNonNull(newId, "newId");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Partner> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> KeyedCommand
            .of(receipts, command.workspace(), granted.person(), command.key())
            .run(stored -> Uni.createFrom().item(stored.result(Partner.class)),
                context -> create(command, context)));
  }

  private Uni<Partner> create(Command command, CommandContext context) {
    Partner created = partnerOf(command);
    return partners.add(created, context).replaceWith(created);
  }

  private Partner partnerOf(Command command) {
    return Partner.create(newId.get(), command.workspace(),
        PartnerLookup.requireType(command.type()), command.name(),
        command.description(), command.extensions(), clock.instant());
  }
}
