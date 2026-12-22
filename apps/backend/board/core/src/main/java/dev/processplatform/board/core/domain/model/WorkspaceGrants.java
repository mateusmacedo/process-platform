package dev.processplatform.board.core.domain.model;

import java.util.Objects;
import java.util.Set;

import dev.processplatform.board.core.BoardError;

/**
 * Quem fez o pedido, pelo ID interno da pessoa, e as permissões de quadros dela
 * no workspace do pedido (ADR 0033).
 */
public record WorkspaceGrants(WorkspaceId workspace, PersonId person,
    Set<BoardPermission> permissions) {

  public WorkspaceGrants {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(person, "person");
    Objects.requireNonNull(permissions, "permissions");
    permissions = Set.copyOf(permissions);
  }

  public boolean allows(BoardPermission permission) {
    return permissions.contains(permission);
  }

  /** Recusa com {@code forbidden} quando falta a permissão. */
  public void require(BoardPermission permission) {
    if (!allows(permission)) {
      throw BoardError.forbidden("Você não tem a permissão "
          + permission.value() + " neste espaço de trabalho");
    }
  }
}
