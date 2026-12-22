package dev.processplatform.process.core.domain.model;

import java.util.Objects;
import java.util.Set;

import dev.processplatform.process.core.ProcessError;

/**
 * Quem fez o pedido, pelo ID interno da pessoa, e as permissões de processos
 * dela no workspace do pedido (ADR 0033).
 */
public record WorkspaceGrants(WorkspaceId workspace, PersonId person,
    Set<ProcessPermission> permissions) {

  public WorkspaceGrants {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(person, "person");
    Objects.requireNonNull(permissions, "permissions");
    permissions = Set.copyOf(permissions);
  }

  public boolean allows(ProcessPermission permission) {
    return permissions.contains(permission);
  }

  /** Recusa com {@code forbidden} quando falta a permissão. */
  public void require(ProcessPermission permission) {
    if (!allows(permission)) {
      throw ProcessError.forbidden("Você não tem a permissão "
          + permission.value() + " neste espaço de trabalho");
    }
  }
}
