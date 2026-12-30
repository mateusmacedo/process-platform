package dev.processplatform.assistance.adapters.in.rest;

import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.SuggestionQueue;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/** A fila, em memória, para o teste ver o que foi enfileirado. */
@Mock
@ApplicationScoped
public class StubQueue implements SuggestionQueue {

  @Inject
  StubStore store;

  @Override
  public Uni<Void> send(WorkspaceId workspace, SuggestionId id) {
    return store.data().send(workspace, id);
  }
}
