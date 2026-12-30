package dev.processplatform.assistance.adapters.in.rest;

import java.util.EnumSet;

import dev.processplatform.assistance.core.application.service.FakeGrants;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.WorkspaceGrants;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.Grants;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/** As permissões que o teste dá à pessoa, no lugar da consulta ao access. */
@Mock
@ApplicationScoped
public class StubGrants implements Grants {

  private FakeGrants grants = new FakeGrants();

  public void clear() {
    grants = new FakeGrants();
  }

  public void allow(WorkspaceId workspace,
      AssistancePermission... permissions) {
    grants.allow(workspace, permissions);
  }

  public void allowEverything(WorkspaceId workspace) {
    grants.allow(workspace, EnumSet.allOf(AssistancePermission.class)
        .toArray(AssistancePermission[]::new));
  }

  public void actAs(PersonId person) {
    grants.actAs(person);
  }

  @Override
  public Uni<WorkspaceGrants> in(WorkspaceId workspace) {
    return grants.in(workspace);
  }
}
