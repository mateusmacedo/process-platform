package dev.processplatform.board.core.application.service;

import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Changes;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Lê o registro de mudanças do workspace com a permissão
 * {@code boards:read} (ADR 0045): a página que a porta {@link Changes} responde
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
        .invoke(granted -> granted.require(BoardPermission.READ))
        .flatMap(granted -> changes.after(command.workspace(),
            command.after()));
  }
}
