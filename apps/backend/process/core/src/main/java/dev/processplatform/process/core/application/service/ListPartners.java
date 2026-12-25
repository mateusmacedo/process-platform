package dev.processplatform.process.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.Partners;
import io.smallrye.mutiny.Uni;

/**
 * Os parceiros do workspace, por tipo e nome, ou só os de um tipo, para quem o
 * administra e para quem desenha processos.
 */
public final class ListPartners {

  /** NOTE: {@code type} nulo lista os dois tipos. */
  public record Command(WorkspaceId workspace, String type) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
    }
  }

  private final Grants grants;
  private final Partners partners;

  public ListPartners(Grants grants, Partners partners) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.partners = Objects.requireNonNull(partners, "partners");
  }

  public Uni<List<Partner>> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(PartnerLookup::requireReader)
        .flatMap(granted -> found(command));
  }

  private Uni<List<Partner>> found(Command command) {
    if (command.type() == null) {
      return partners.list(command.workspace());
    }
    return partners.list(command.workspace(),
        PartnerLookup.requireType(command.type()));
  }
}
