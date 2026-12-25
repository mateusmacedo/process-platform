package dev.processplatform.process.core.application.service;

import java.util.Objects;

import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.Partners;
import io.smallrye.mutiny.Uni;

/**
 * Um parceiro do workspace, para quem o administra e para quem desenha
 * processos.
 */
public final class ViewPartner {

  public record Command(WorkspaceId workspace, PartnerId partner) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(partner, "partner");
    }
  }

  private final Grants grants;
  private final Partners partners;

  public ViewPartner(Grants grants, Partners partners) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.partners = Objects.requireNonNull(partners, "partners");
  }

  public Uni<Partner> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(PartnerLookup::requireReader)
        .flatMap(granted -> PartnerLookup.require(partners,
            command.workspace(), command.partner()));
  }
}
