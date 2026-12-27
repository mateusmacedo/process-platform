package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * O disparo dos Inícios por tempo sem o banco: guarda cada pedido e responde o
 * que o teste mandar; sem mandar, uma execução nova por ocorrência.
 */
class FakeTimerStarts implements TimerStartActivities {

  private final List<TimerStartInput> asked = new CopyOnWriteArrayList<>();
  private final AtomicReference<Function<TimerStartInput, TimerStartOutcome>> answer = new AtomicReference<>(
      input -> new TimerStartOutcome("fired", "r-" + (input.occurrences() + 1),
          null));

  @Override
  public TimerStartOutcome fireStart(TimerStartInput input) {
    asked.add(input);
    return answer.get().apply(input);
  }

  void answering(Function<TimerStartInput, TimerStartOutcome> next) {
    answer.set(next);
  }

  /** Os disparos pedidos, na ordem. */
  List<TimerStartInput> asked() {
    return List.copyOf(asked);
  }
}
