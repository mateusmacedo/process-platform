package dev.processplatform.assistance.consumer.adapters.in.queue;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Multi;
import jakarta.enterprise.context.ApplicationScoped;

/** O fornecedor que termina a volta sem pedir ferramenta, ou quebra. */
@Mock
@ApplicationScoped
public class StubInference implements TurnInference {

  private final List<TurnRequest> requests = new ArrayList<>();
  private Runnable meanwhile = () -> {
  };
  private RuntimeException failure;
  private final Deque<List<InferenceEvent>> scripted = new ArrayDeque<>();

  public void clear() {
    requests.clear();
    meanwhile = () -> {
    };
    failure = null;
    scripted.clear();
  }

  /** O que a próxima volta ainda não roteirizada entrega, na ordem. */
  public void answerNextWith(InferenceEvent... events) {
    scripted.add(List.of(events));
  }

  public void duringTheTurn(Runnable action) {
    meanwhile = action;
  }

  public void breakWith(RuntimeException cause) {
    failure = cause;
  }

  public List<TurnRequest> requests() {
    return List.copyOf(requests);
  }

  @Override
  public Multi<InferenceEvent> turn(TurnRequest request) {
    return Multi.createFrom().deferred(() -> {
      requests.add(request);
      meanwhile.run();
      if (failure != null) {
        return Multi.createFrom().failure(failure);
      }
      return scripted.isEmpty()
          ? Multi.createFrom().item(ended(InferenceUsage.NONE))
          : Multi.createFrom().iterable(scripted.poll());
    });
  }

  static InferenceEvent ended(InferenceUsage usage) {
    return new InferenceEvent.TurnEnded(TurnStatus.COMPLETED, usage,
        Duration.ZERO);
  }

  @Override
  public long maxCostMicros(TurnRequest request) {
    return 1_000;
  }
}
