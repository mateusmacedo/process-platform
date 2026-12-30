package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.port.out.SpendReservations;
import io.smallrye.mutiny.Uni;

/**
 * As reservas em memória: confere o teto do mês e grava de uma vez, por
 * sugestão, tentativa e número; a que não é liquidada continua contada.
 */
final class InMemoryReservations implements SpendReservations {

  record Reservation(int attempt, int call, long micros, boolean settled) {
  }

  private final InMemoryAssistance store;
  private final Map<String, Reservation> reservations = new LinkedHashMap<>();
  private final Map<String, Instant> months = new LinkedHashMap<>();

  InMemoryReservations(InMemoryAssistance store) {
    this.store = store;
  }

  List<Reservation> all() {
    return List.copyOf(reservations.values());
  }

  long committed() {
    return reservations.values().stream().mapToLong(Reservation::micros).sum();
  }

  @Override
  public Uni<Boolean> reserve(Suggestion attempted, int call,
      long ceilingMicros, Instant at) {
    return Uni.createFrom().item(() -> {
      long spent = awaitResult(store.of(attempted.workspace(), at))
          .committedMicros();
      if (spent + ceilingMicros > InMemoryAssistance.LIMIT_MICROS
          || reservations.containsKey(key(attempted, call))) {
        return false;
      }
      reservations.put(key(attempted, call), new Reservation(
          attempted.attempts(), call, ceilingMicros, false));
      months.put(key(attempted, call), at);
      store.spend(attempted.workspace(), ceilingMicros, at);
      return true;
    });
  }

  @Override
  public Uni<Void> settle(Suggestion attempted, int call, long costMicros,
      Instant at) {
    return Uni.createFrom().item(() -> {
      String key = key(attempted, call);
      Reservation open = reservations.get(key);
      if (open != null && !open.settled()) {
        reservations.put(key,
            new Reservation(open.attempt(), call, costMicros, true));
        store.spend(attempted.workspace(), costMicros - open.micros(),
            months.get(key));
      }
      return null;
    });
  }

  private static String key(Suggestion attempted, int call) {
    return attempted.id().value() + "#" + attempted.attempts() + "#" + call;
  }
}
