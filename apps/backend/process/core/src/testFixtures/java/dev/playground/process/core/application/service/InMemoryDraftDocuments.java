package dev.playground.process.core.application.service;

import java.util.HashMap;
import java.util.Map;

import dev.playground.process.core.domain.model.DraftRevisionId;
import dev.playground.process.core.domain.model.ProcessDocument;
import dev.playground.process.core.domain.model.ProcessId;
import dev.playground.process.core.domain.model.WorkspaceId;
import dev.playground.process.core.domain.port.out.DraftDocuments;
import io.smallrye.mutiny.Uni;

/** Os objetos imutáveis dos rascunhos, em memória. */
public class InMemoryDraftDocuments implements DraftDocuments {

  private final Map<String, ProcessDocument> stored = new HashMap<>();

  public void clear() {
    stored.clear();
  }

  public int size() {
    return stored.size();
  }

  public ProcessDocument get(WorkspaceId workspace, ProcessId id,
      DraftRevisionId revision) {
    return stored.get(key(workspace, id, revision));
  }

  @Override
  public Uni<Void> put(WorkspaceId workspace, ProcessId id,
      DraftRevisionId revision, ProcessDocument document) {
    return Uni.createFrom().voidItem()
        .invoke(() -> stored.put(key(workspace, id, revision), document));
  }

  @Override
  public Uni<ProcessDocument> find(WorkspaceId workspace, ProcessId id,
      DraftRevisionId revision) {
    return Uni.createFrom()
        .item(() -> stored.get(key(workspace, id, revision)));
  }

  private static String key(WorkspaceId workspace, ProcessId id,
      DraftRevisionId revision) {
    return workspace.value() + "/" + id.value() + "/" + revision.value();
  }
}
