package dev.playground.access.core.domain.model;

import java.util.Objects;

/**
 * NOTE: {@code version} é a versão gravada que foi lida, e zero para um
 * workspace que ainda não tem versão; a gravação é recusada se outra chegou
 * antes. {@code deleted} marca a exclusão lógica: o repositório não devolve um
 * workspace excluído.
 */
public record Workspace(WorkspaceId id, String name, long version,
    boolean deleted) {

  private static final long UNSAVED = 0;

  public Workspace {
    Objects.requireNonNull(id, "id");
    name = DisplayName.require(name, "workspace");
  }

  public Workspace(WorkspaceId id, String name, long version) {
    this(id, name, version, false);
  }

  public Workspace(WorkspaceId id, String name) {
    this(id, name, UNSAVED);
  }

  public Workspace renamedTo(String newName) {
    return new Workspace(id, newName, version, deleted);
  }

  public Workspace markedDeleted() {
    return new Workspace(id, name, version, true);
  }
}
