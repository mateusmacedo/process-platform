package dev.processplatform.integration.adapters.in.rest;

import dev.processplatform.integration.core.application.service.StubWorkspaceStatus;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.WorkspaceStatusQuery;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/** A situação do workspace nos testes da API, sem chamar o access. */
@Mock
@ApplicationScoped
public class StubbedWorkspaceStatus implements WorkspaceStatusQuery {

  private StubWorkspaceStatus status = new StubWorkspaceStatus();

  public void clear() {
    status = new StubWorkspaceStatus();
  }

  public void deleted() {
    status.deleted();
  }

  public void unavailable() {
    status.unavailable();
  }

  @Override
  public Uni<Boolean> isDeleted(WorkspaceId workspace) {
    return status.isDeleted(workspace);
  }
}
