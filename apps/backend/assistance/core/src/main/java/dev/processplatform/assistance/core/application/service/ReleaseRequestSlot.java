package dev.processplatform.assistance.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.assistance.core.domain.model.OpenRequests;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.OpenRequestStore;
import io.smallrye.mutiny.Uni;

/**
 * Libera a vaga de um pedido que terminou. A vaga que não se libera deixa de
 * contar no prazo dela.
 */
public final class ReleaseRequestSlot {

  private static final int ATTEMPTS = 5;

  public record Command(WorkspaceId workspace, PersonId person,
      SuggestionId suggestion) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(person, "person");
      Objects.requireNonNull(suggestion, "suggestion");
    }
  }

  private final OpenRequestStore store;
  private final Clock clock;

  public ReleaseRequestSlot(OpenRequestStore store, Clock clock) {
    this.store = Objects.requireNonNull(store, "store");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /**
   * WHY: o desfecho já foi gravado quando a vaga é devolvida; a falha daqui
   * vira aviso, e a vaga vence pelo prazo.
   */
  public Uni<Void> execute(Command command) {
    return Uni.createFrom().deferred(() -> release(command, 1)).onFailure()
        .recoverWithUni(cause -> {
          store.keptUntilDeadline(command.workspace(), command.suggestion(),
              cause);
          return Uni.createFrom().voidItem();
        });
  }

  private Uni<Void> release(Command command, int attempt) {
    return store.of(command.workspace(), command.person())
        .flatMap(current -> {
          OpenRequests changed = current.releasing(command.suggestion(),
              clock.instant());
          return changed.equals(current)
              ? Uni.createFrom().voidItem()
              : save(command, changed, attempt);
        });
  }

  private Uni<Void> save(Command command, OpenRequests changed, int attempt) {
    return store.save(command.workspace(), command.person(), changed)
        .flatMap(saved -> {
          if (saved.booleanValue()) {
            return Uni.createFrom().voidItem();
          }
          if (attempt == ATTEMPTS) {
            store.gaveUp(command.workspace(), command.suggestion(), attempt);
            return Uni.createFrom().voidItem();
          }
          return release(command, attempt + 1);
        });
  }
}
