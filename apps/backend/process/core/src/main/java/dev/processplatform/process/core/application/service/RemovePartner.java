package dev.processplatform.process.core.application.service;

import java.util.Objects;

import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.Partners;
import io.smallrye.mutiny.Uni;

/** Tira o parceiro do workspace, sobre a revisão que quem pede leu. */
public final class RemovePartner {

  /** NOTE: {@code expected} é a revisão que quem pede leu ({@code If-Match}). */
  public record Command(WorkspaceId workspace, PartnerId partner,
      long expected) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(partner, "partner");
    }
  }

  private final Grants grants;
  private final Partners partners;

  public RemovePartner(Grants grants, Partners partners) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.partners = Objects.requireNonNull(partners, "partners");
  }

  public Uni<Void> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.MANAGE_WORKSPACE))
        .flatMap(granted -> PartnerLookup.require(partners,
            command.workspace(), command.partner()))
        .invoke(read -> read.requireRevision(command.expected()))
        .flatMap(partners::remove);
  }
}
