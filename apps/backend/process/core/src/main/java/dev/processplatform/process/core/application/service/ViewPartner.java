package dev.processplatform.process.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PartnerUsage;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.Partners;
import io.smallrye.mutiny.Uni;

/**
 * Um parceiro do workspace e os processos que o usam (ADR 0059), para quem o
 * administra e para quem desenha processos.
 */
public final class ViewPartner {

  public record Command(WorkspaceId workspace, PartnerId partner) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(partner, "partner");
    }
  }

  /** O parceiro e, por nome, os processos com versão publicada que o cita. */
  public record Result(Partner partner, List<PartnerUsage> usedBy) {

    public Result {
      Objects.requireNonNull(partner, "partner");
      usedBy = List.copyOf(usedBy);
    }
  }

  private final Grants grants;
  private final Partners partners;
  private final Definitions definitions;

  public ViewPartner(Grants grants, Partners partners,
      Definitions definitions) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.partners = Objects.requireNonNull(partners, "partners");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
  }

  public Uni<Result> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(PartnerLookup::requireReader)
        .flatMap(granted -> PartnerLookup.require(partners,
            command.workspace(), command.partner()))
        .flatMap(found -> PartnerUsages
            .of(partners, definitions, command.workspace(), command.partner())
            .map(usages -> new Result(found, usages)));
  }
}
