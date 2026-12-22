package dev.processplatform.access.core.application.service;

import java.util.Objects;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.Grants;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.access.core.domain.port.out.Memberships;
import io.smallrye.mutiny.Uni;

public final class RemoveMember {

  private final ResolveGrants resolveGrants;
  private final Memberships memberships;

  public RemoveMember(ResolveGrants resolveGrants, Memberships memberships) {
    this.resolveGrants = Objects.requireNonNull(resolveGrants,
        "resolveGrants");
    this.memberships = Objects.requireNonNull(memberships, "memberships");
  }

  // WHY: o members:manage vem antes de buscar o membro, para quem não gerencia
  // membros não descobrir quem participa por este caminho (ADR 0033).
  public Uni<Void> execute(Actor actor, WorkspaceId workspace,
      PersonId person) {
    Objects.requireNonNull(person, "person");
    return resolveGrants.execute(actor, workspace)
        .invoke(Grants::requireMemberManagement)
        .flatMap(grants -> memberships.find(workspace, person).onItem()
            .ifNull()
            .failWith(() -> AccessError.notFound("Membro não encontrado"))
            .invoke(grants::requireRemovable))
        .flatMap(memberships::remove);
  }
}
