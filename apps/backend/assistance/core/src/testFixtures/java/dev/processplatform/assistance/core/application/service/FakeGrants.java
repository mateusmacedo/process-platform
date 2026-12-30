package dev.processplatform.assistance.core.application.service;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.WorkspaceGrants;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * As permissões de quem pede por workspace, como o {@code access} diria; a
 * pessoa pode trocar entre os pedidos, para simular duas pessoas.
 */
public final class FakeGrants implements Grants {

  public static final PersonId ANA = new PersonId("p-ana");
  public static final PersonId BRUNO = new PersonId("p-bruno");

  private final Map<WorkspaceId, Set<AssistancePermission>> granted = new HashMap<>();
  private PersonId person = ANA;

  public FakeGrants allow(WorkspaceId workspace,
      AssistancePermission... permissions) {
    Set<AssistancePermission> set = EnumSet
        .noneOf(AssistancePermission.class);
    set.addAll(List.of(permissions));
    granted.put(workspace, set);
    return this;
  }

  public FakeGrants actAs(PersonId next) {
    person = next;
    return this;
  }

  @Override
  public Uni<WorkspaceGrants> in(WorkspaceId workspace) {
    Set<AssistancePermission> permissions = granted.get(workspace);
    return permissions == null
        ? Uni.createFrom().failure(AssistanceError.notFound())
        : Uni.createFrom().item(
            new WorkspaceGrants(workspace, person, permissions));
  }
}
