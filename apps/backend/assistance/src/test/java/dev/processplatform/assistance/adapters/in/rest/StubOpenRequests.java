package dev.processplatform.assistance.adapters.in.rest;

import dev.processplatform.assistance.core.application.service.InMemoryOpenRequests;
import dev.processplatform.assistance.core.domain.model.OpenRequests;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.OpenRequestStore;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/** As vagas de pedidos abertos, em memória. */
@Mock
@ApplicationScoped
public class StubOpenRequests implements OpenRequestStore {

  private InMemoryOpenRequests requests = new InMemoryOpenRequests();

  public void clear() {
    requests = new InMemoryOpenRequests();
  }

  @Override
  public Uni<OpenRequests> of(WorkspaceId workspace, PersonId person) {
    return requests.of(workspace, person);
  }

  @Override
  public Uni<Boolean> save(WorkspaceId workspace, PersonId person,
      OpenRequests changed) {
    return requests.save(workspace, person, changed);
  }

  @Override
  public void gaveUp(WorkspaceId workspace, SuggestionId suggestion,
      int attempts) {
    requests.gaveUp(workspace, suggestion, attempts);
  }

  @Override
  public void keptUntilDeadline(WorkspaceId workspace, SuggestionId suggestion,
      Throwable cause) {
    requests.keptUntilDeadline(workspace, suggestion, cause);
  }
}
