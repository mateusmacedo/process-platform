package dev.processplatform.integration.adapters.in.rest;

import java.util.EnumSet;
import java.util.Set;

import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WorkspaceGrants;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.Grants;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/** As permissões que o teste dá à pessoa, no lugar da consulta ao access. */
@Mock
@ApplicationScoped
public class InMemoryGrants implements Grants {

  private Set<IntegrationPermission> permissions = EnumSet
      .allOf(IntegrationPermission.class);

  public void grant(Set<IntegrationPermission> granted) {
    permissions = EnumSet.copyOf(granted.isEmpty()
        ? EnumSet.noneOf(IntegrationPermission.class)
        : granted);
  }

  @Override
  public Uni<WorkspaceGrants> in(WorkspaceId workspace) {
    return Uni.createFrom().item(new WorkspaceGrants(workspace,
        new PersonId("p-1"), permissions));
  }
}
