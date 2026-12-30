package dev.processplatform.inference;

import java.time.Duration;
import java.util.Map;

import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.subscription.Cancellable;
import io.smallrye.mutiny.subscription.MultiEmitter;

/**
 * Entrega a volta ao adaptador do fornecedor que ela pede, e a nenhum outro,
 * com o mesmo prazo para todos. Fornecedor sem adaptador fica fora do ar.
 */
public final class TurnInferenceByProvider implements TurnInference {

  private final Map<InferenceProvider, TurnInference> adapters;

  public TurnInferenceByProvider(
      Map<InferenceProvider, TurnInference> adapters) {
    this.adapters = Map.copyOf(adapters);
  }

  @Override
  public Multi<InferenceEvent> turn(TurnRequest request) {
    TurnInference adapter = adapters.get(request.provider());
    if (adapter == null) {
      return Multi.createFrom().<InferenceEvent>item(new TurnEnded(
          TurnStatus.UNAVAILABLE, InferenceUsage.NONE, Duration.ZERO));
    }
    return Multi.createFrom()
        .emitter(events -> forwardUntilTimeout(adapter, request, events));
  }

  // WHY: no prazo a volta termina sem fim, porque o que foi gerado é
  // desconhecido, e o pedido é cancelado antes, para o fornecedor parar de
  // gerar mesmo com eventos guardados à espera de uma ferramenta lenta. O
  // select().first(prazo) do Mutiny 3.3.0 conclui sem cancelar a origem.
  private static void forwardUntilTimeout(TurnInference adapter,
      TurnRequest request, MultiEmitter<? super InferenceEvent> events) {
    Cancellable turn = adapter.turn(request)
        .subscribe().with(events::emit, events::fail, events::complete);
    Cancellable deadline = Uni.createFrom().voidItem()
        .onItem().delayIt().by(request.timeout())
        .subscribe().with(due -> {
          turn.cancel();
          events.complete();
        });
    events.onTermination(() -> {
      deadline.cancel();
      turn.cancel();
    });
  }

  @Override
  public long maxCostMicros(TurnRequest request) {
    TurnInference adapter = adapters.get(request.provider());
    return adapter == null ? 0 : adapter.maxCostMicros(request);
  }
}
