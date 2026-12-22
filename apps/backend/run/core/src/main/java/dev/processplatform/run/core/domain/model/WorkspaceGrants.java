package dev.processplatform.run.core.domain.model;

import java.util.Objects;
import java.util.Set;

import dev.processplatform.run.core.RunError;

/**
 * Quem fez o pedido, pelo ID interno da pessoa, e as permissões de execuções
 * dela no workspace do pedido (ADR 0033).
 */
public record WorkspaceGrants(WorkspaceId workspace, PersonId person,
    Set<RunPermission> permissions) {

  public WorkspaceGrants {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(person, "person");
    permissions = Set.copyOf(permissions);
  }

  /** Recusa com {@code forbidden} quando falta a permissão. */
  public void require(RunPermission permission) {
    if (!permissions.contains(permission)) {
      throw RunError.forbidden("Você não tem a permissão " + permission.value()
          + " neste espaço de trabalho");
    }
  }
}
