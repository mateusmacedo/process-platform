package dev.processplatform.task.core.application.service;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.Changes;
import dev.processplatform.task.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Lê o registro de mudanças do workspace com a permissão
 * {@code tasks:read} (ADR 0045): a página que a porta {@link Changes} responde
 * para o cursor. O cursor, a página, a margem e a retenção são regras do
 * registro, que o adaptador da porta aplica.
 */
public final class ListChanges {

  /** NOTE: {@code after} vazio pede a posição atual. */
  public record Command(WorkspaceId workspace, Optional<String> after) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(after, "after");
    }
  }

  private final Grants grants;
  private final Changes changes;

  public ListChanges(Grants grants, Changes changes) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.changes = Objects.requireNonNull(changes, "changes");
  }

  public Uni<Changes.Page> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(TaskPermission.READ))
        .flatMap(granted -> changes.after(command.workspace(),
            command.after()));
  }
}
