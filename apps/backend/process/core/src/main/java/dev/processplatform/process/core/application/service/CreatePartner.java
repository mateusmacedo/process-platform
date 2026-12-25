package dev.processplatform.process.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerExtensions;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.Partners;
import io.smallrye.mutiny.Uni;

/** Cadastra no workspace uma empresa ou um papel. */
public final class CreatePartner {

  /** NOTE: {@code description} nula falta. */
  public record Command(WorkspaceId workspace, String type, String name,
      String description, PartnerExtensions extensions) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(extensions, "extensions");
    }
  }

  private final Grants grants;
  private final Partners partners;
  private final Clock clock;
  private final Supplier<PartnerId> newId;

  public CreatePartner(Grants grants, Partners partners, Clock clock,
      Supplier<PartnerId> newId) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.partners = Objects.requireNonNull(partners, "partners");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.newId = Objects.requireNonNull(newId, "newId");
  }

  public Uni<Partner> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.MANAGE_WORKSPACE))
        .map(granted -> partnerOf(command))
        .flatMap(created -> partners.add(created).replaceWith(created));
  }

  private Partner partnerOf(Command command) {
    return Partner.create(newId.get(), command.workspace(),
        PartnerLookup.requireType(command.type()), command.name(),
        command.description(), command.extensions(), clock.instant());
  }
}
