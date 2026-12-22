package dev.processplatform.task.core.application.service;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.WorkspaceGrants;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * As permissões de quem pede por workspace, como o {@code access} diria; a
 * pessoa pode trocar entre os pedidos, para simular duas pessoas.
 */
public class FakeGrants implements Grants {

  public static final PersonId ANA = new PersonId("p-ana");

  private PersonId person = ANA;
  private final Map<WorkspaceId, Set<TaskPermission>> granted = new HashMap<>();

  public FakeGrants allow(WorkspaceId workspace,
      TaskPermission... permissions) {
    Set<TaskPermission> set = EnumSet.noneOf(TaskPermission.class);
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
    PersonId asking = person;
    return Uni.createFrom().item(() -> new WorkspaceGrants(workspace, asking,
        granted.getOrDefault(workspace, Set.of())));
  }
}
