package dev.processplatform.integration.adapters.in.rest;

import dev.processplatform.integration.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.integration.core.domain.model.WorkspaceClosure;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.WorkspaceClosures;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/** As marcas de workspace excluído dos testes da API, sem DynamoDB. */
@Mock
@ApplicationScoped
public class InMemoryWorkspaceClosureStore implements WorkspaceClosures {

  private InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();

  public void clear() {
    closures = new InMemoryWorkspaceClosures();
  }

  @Override
  public Uni<Void> markClosed(WorkspaceClosure closure) {
    return closures.markClosed(closure);
  }

  @Override
  public Uni<Boolean> isClosed(WorkspaceId workspace) {
    return closures.isClosed(workspace);
  }
}
