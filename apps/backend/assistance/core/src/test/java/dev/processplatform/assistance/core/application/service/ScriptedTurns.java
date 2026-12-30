package dev.processplatform.assistance.core.application.service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.ToolCall;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnContinuation;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.smallrye.mutiny.Multi;

/**
 * O fornecedor que responde as voltas na ordem escrita, guarda os pedidos e
 * roda o que o teste quiser que aconteça durante a volta.
 *
 * <p>
 * WHY: a volta sem roteiro termina vazia, porque uma exceção aqui viraria
 * "fornecedor fora do ar" no laço e esconderia o erro do teste.
 */
final class ScriptedTurns implements TurnInference {

  static final long CEILING = 3_000;
  static final InferenceUsage USAGE = new InferenceUsage("modelo-1", 900, 100,
      2_500);

  private final Deque<Supplier<Multi<InferenceEvent>>> script = new ArrayDeque<>();
  private final List<TurnRequest> requests = new ArrayList<>();
  private int cancellations;

  ScriptedTurns then(InferenceEvent... events) {
    return then(() -> {
    }, events);
  }

  ScriptedTurns then(Runnable meanwhile, InferenceEvent... events) {
    script.add(() -> {
      meanwhile.run();
      return Multi.createFrom().items(events);
    });
    return this;
  }

  /** A volta que nunca termina, até alguém desistir dela. */
  ScriptedTurns thenHang(Runnable meanwhile) {
    script.add(() -> {
      meanwhile.run();
      return Multi.createFrom().<InferenceEvent>emitter(emitter -> {
      }).onCancellation().invoke(() -> cancellations++);
    });
    return this;
  }

  ScriptedTurns thenBreak() {
    script.add(() -> Multi.createFrom()
        .failure(new IllegalStateException("conexão caiu")));
    return this;
  }

  List<TurnRequest> requests() {
    return List.copyOf(requests);
  }

  int cancellations() {
    return cancellations;
  }

  static InferenceEvent call(String callId, String tool, String item) {
    return new InferenceEvent.ToolRequested(
        new ToolCall(callId, tool, Map.of("id", item)));
  }

  static InferenceEvent deliver(String item) {
    return call("call-" + item, FakeTools.PART, item);
  }

  static InferenceEvent completed() {
    return ended(TurnStatus.COMPLETED, USAGE);
  }

  static InferenceEvent completedWith(TurnContinuation continuation) {
    return new InferenceEvent.TurnEnded(TurnStatus.COMPLETED, USAGE,
        java.time.Duration.ZERO, continuation);
  }

  static InferenceEvent ended(TurnStatus status, InferenceUsage usage) {
    return new InferenceEvent.TurnEnded(status, usage, java.time.Duration.ZERO);
  }

  @Override
  public Multi<InferenceEvent> turn(TurnRequest request) {
    return Multi.createFrom().deferred(() -> {
      requests.add(request);
      return script.isEmpty()
          ? Multi.createFrom()
              .item(ended(TurnStatus.COMPLETED, InferenceUsage.NONE))
          : script.poll().get();
    });
  }

  @Override
  public long maxCostMicros(TurnRequest request) {
    return CEILING;
  }
}
