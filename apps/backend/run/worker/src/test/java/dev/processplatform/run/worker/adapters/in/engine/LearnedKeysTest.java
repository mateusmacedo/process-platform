package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.run.core.domain.model.CorrelationSamples.ORDER;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.STORE;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.value;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.RunKeyOwner;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.run.core.domain.model.AddressedMessage;

/** As chaves que as mensagens da fila do workflow vão preencher. */
class LearnedKeysTest {

  private static final AddressedMessage FIRST = message("m-1");
  private static final AddressedMessage SECOND = message("m-2");
  private static final RunKeyValue WITHOUT_VALUE = new RunKeyValue(
      RunKeyOwner.RUN, ORDER.id(), Map.of(), List.of("Número do pedido"));

  private final LearnedKeys learned = new LearnedKeys();

  private static AddressedMessage message(String id) {
    return new AddressedMessage(id, "evt-" + id, "token-1", "pagamento",
        Map.of());
  }

  private static RunState stateWith(RunKeyValue... keys) {
    return new RunState(RunState.Status.RUNNING, List.of(), 2, List.of(),
        Map.of(), null, null, Map.of(), Map.of(), List.of(keys));
  }

  @Test
  void withAnEmptyQueueTheStateIsTheSame() {
    RunState state = stateWith(value(ORDER, 7.0));

    assertSame(state, learned.ahead(state));
  }

  @Test
  void theQueuedMessageFillsTheKeyThatIsStillFree() {
    learned.queue(FIRST, List.of(value(ORDER, 7.0)));
    learned.queue(SECOND, List.of(value(ORDER, 8.0), value(STORE, "SP")));

    assertEquals(List.of(value(ORDER, 7.0), value(STORE, "SP")),
        learned.ahead(stateWith()).keys());
  }

  @Test
  void theKeyWithoutAValueIsReplacedAndTheFilledOneIsKept() {
    learned.queue(FIRST, List.of(value(ORDER, 7.0)));

    assertEquals(List.of(value(ORDER, 7.0)),
        learned.ahead(stateWith(WITHOUT_VALUE)).keys());
    assertEquals(List.of(value(ORDER, 9.0)),
        learned.ahead(stateWith(value(ORDER, 9.0))).keys());
  }

  @Test
  void theMessageThatLeftTheQueueNoLongerCounts() {
    learned.queue(FIRST, List.of(value(ORDER, 7.0)));
    learned.queue(SECOND, List.of(WITHOUT_VALUE));
    learned.leave(FIRST);

    assertEquals(List.of(), learned.ahead(stateWith()).keys());
  }
}
