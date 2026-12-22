package dev.processplatform.process.core.application.service;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceGrants;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** As permissões de uma pessoa por workspace, como o {@code access} diria. */
public class FakeGrants implements Grants {

  public static final PersonId ANA = new PersonId("p-ana");

  private final PersonId person;
  private final Map<WorkspaceId, Set<ProcessPermission>> granted = new HashMap<>();

  public FakeGrants() {
    this(ANA);
  }

  public FakeGrants(PersonId person) {
    this.person = person;
  }

  public FakeGrants allow(WorkspaceId workspace,
      ProcessPermission... permissions) {
    Set<ProcessPermission> set = EnumSet.noneOf(ProcessPermission.class);
    set.addAll(List.of(permissions));
    granted.put(workspace, set);
    return this;
  }

  public FakeGrants allowAll(WorkspaceId workspace) {
    return allow(workspace, ProcessPermission.values());
  }

  @Override
  public Uni<WorkspaceGrants> in(WorkspaceId workspace) {
    return Uni.createFrom().item(new WorkspaceGrants(workspace, person,
        granted.getOrDefault(workspace, Set.of())));
  }
}
