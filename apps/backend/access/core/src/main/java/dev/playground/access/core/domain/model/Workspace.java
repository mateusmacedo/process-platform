package dev.playground.access.core.domain.model;

import java.util.Comparator;
import java.util.Locale;
import java.util.Objects;

/**
 * NOTE: {@code version} é a versão gravada que foi lida, e zero para um
 * workspace que ainda não tem versão; a gravação é recusada se outra chegou
 * antes. {@code deleted} marca a exclusão lógica: o repositório não devolve um
 * workspace excluído.
 */
public record Workspace(WorkspaceId id, String name, long version,
    boolean deleted) {

  /**
   * WHY: a ordem de toda listagem de workspaces: por nome sem espaços nas
   * pontas e sem diferenciar maiúsculas, com desempate pelo id. A porta
   * {@code Workspaces}, o caso de uso e os repositórios de teste usam esta.
   */
  public static final Comparator<Workspace> BY_NAME = Comparator
      .comparing(Workspace::normalizedName)
      .thenComparing(workspace -> workspace.id().value());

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

  public String normalizedName() {
    return name.strip().toLowerCase(Locale.ROOT);
  }

  public Workspace renamedTo(String newName) {
    return new Workspace(id, newName, version, deleted);
  }

  public Workspace markedDeleted() {
    return new Workspace(id, name, version, true);
  }
}
