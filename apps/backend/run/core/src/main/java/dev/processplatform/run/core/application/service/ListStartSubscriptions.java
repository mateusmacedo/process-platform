package dev.processplatform.run.core.application.service;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.LastStart;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartSubscription;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.StartSubscriptions;
import io.smallrye.mutiny.Uni;

/**
 * Lista os vínculos por evento de um quadro, com o próximo disparo e a última
 * ocorrência de cada Início deles, com a permissão {@code executions:read}.
 *
 * <p>
 * NOTE: a recusa do quadro, como a coluna cheia, não está aqui: quem a tem é o
 * {@code board}.
 */
public final class ListStartSubscriptions {

  public record Command(WorkspaceId workspace, BoardId board) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
    }
  }

  /** Um vínculo por evento e as últimas ocorrências dos Inícios do quadro. */
  public record Listed(StartBinding binding, List<LastStart> last) {

    public Listed {
      Objects.requireNonNull(binding, "binding");
      last = List.copyOf(last);
    }

    /** O próximo disparo do Início por tempo, vazio quando não há outro. */
    public Optional<Instant> nextOf(StartSubscription start) {
      return start.nextAfter(binding.occurrencesOf(start, last));
    }

    public Optional<LastStart> lastOf(StartSubscription start) {
      return binding.lastOf(start, last);
    }
  }

  private final Grants grants;
  private final StartSubscriptions subscriptions;

  public ListStartSubscriptions(Grants grants,
      StartSubscriptions subscriptions) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.subscriptions = Objects.requireNonNull(subscriptions,
        "subscriptions");
  }

  public Uni<List<Listed>> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(RunPermission.READ))
        .flatMap(granted -> subscriptions.lastIn(command.workspace(),
            command.board()))
        .flatMap(last -> subscriptions.activeIn(command.workspace())
            .map(bindings -> bindings.stream()
                .filter(binding -> binding.board().equals(command.board()))
                .map(binding -> new Listed(binding, last)).toList()));
  }
}
