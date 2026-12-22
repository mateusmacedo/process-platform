package dev.processplatform.board.core.application.service;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.WorkspaceGrants;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** As permissões que cada teste dá à pessoa; sem elas, nenhuma. */
class FixedGrants implements Grants {

  static final PersonId ANA = new PersonId("p-ana");

  private final Map<WorkspaceId, Set<BoardPermission>> granted = new HashMap<>();

  FixedGrants allow(WorkspaceId workspace, BoardPermission... permissions) {
    Set<BoardPermission> set = EnumSet.noneOf(BoardPermission.class);
    set.addAll(Set.of(permissions));
    granted.put(workspace, set);
    return this;
  }

  @Override
  public Uni<WorkspaceGrants> in(WorkspaceId workspace) {
    return Uni.createFrom().item(() -> new WorkspaceGrants(workspace, ANA,
        granted.getOrDefault(workspace, Set.of())));
  }
}
