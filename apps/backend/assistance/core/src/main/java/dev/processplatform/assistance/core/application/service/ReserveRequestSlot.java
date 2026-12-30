package dev.processplatform.assistance.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.OpenRequests;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.OpenRequestStore;
import io.smallrye.mutiny.Uni;

/**
 * Reserva a vaga de um pedido aberto, no máximo {@value OpenRequests#LIMIT} por
 * pessoa e espaço. Reservar de novo o mesmo pedido não muda nada.
 */
public final class ReserveRequestSlot {

  private static final int ATTEMPTS = 5;

  public record Command(WorkspaceId workspace, PersonId person,
      SuggestionId suggestion, Instant deadline) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(person, "person");
      Objects.requireNonNull(suggestion, "suggestion");
      Objects.requireNonNull(deadline, "deadline");
    }
  }

  private final OpenRequestStore store;
  private final Clock clock;

  public ReserveRequestSlot(OpenRequestStore store, Clock clock) {
    this.store = Objects.requireNonNull(store, "store");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Void> execute(Command command) {
    return reserve(command, 1);
  }

  private Uni<Void> reserve(Command command, int attempt) {
    return store.of(command.workspace(), command.person())
        .flatMap(current -> {
          OpenRequests changed = current
              .reserving(command.suggestion(), command.deadline(),
                  clock.instant())
              .orElseThrow(AssistanceError::tooManySuggestions);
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
            return Uni.createFrom().failure(AssistanceError.slotBusy());
          }
          return reserve(command, attempt + 1);
        });
  }
}
