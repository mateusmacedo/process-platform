package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.PAID;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.ORDER;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.STORE;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.fromContext;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.value;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.withoutValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.RunKeyCriterion;
import dev.processplatform.process.graph.domain.model.RunKeyOwner;
import dev.processplatform.run.core.domain.model.AwaitedKey;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.CorrelationKeys;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageListenerView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageListeners;
import dev.processplatform.run.worker.adapters.in.engine.RetainedLookup.RetainedWait;
import io.temporal.common.converter.DataConverter;
import io.temporal.common.converter.GlobalDataConverter;

/**
 * As chaves de correlação no JSON que o Temporal guarda no histórico: o que o
 * workflow manda é o que a atividade lê.
 */
class CorrelationPayloadsTest {

  private static final DataConverter CONVERTER = GlobalDataConverter.get();
  private static final List<RunKeyCriterion> COMPUTED = List
      .of(fromContext(ORDER, 7.0), withoutValue(STORE));

  private static <T> T readBack(T sent, Class<T> type) {
    return CONVERTER.fromPayload(CONVERTER.toPayload(sent).orElseThrow(),
        type, type);
  }

  @Test
  void theProjectionKeepsTheKeyComputedFromTheData() {
    List<AwaitedKey> keys = COMPUTED.stream()
        .map(criterion -> new AwaitedKey(criterion, RunKeyOwner.RUN))
        .toList();
    Projection sent = new Projection("w-1", "r-1",
        List.of(new CorrelationKeys(List.of(value(ORDER, 7.0))),
            new MessageListeners(List.of(new MessageListenerView("r",
                "Receber", "token-2", PAID, null, keys)))),
        "evt-1", "corr-1", null);

    assertEquals(sent, readBack(sent, Projection.class));
  }

  @Test
  void theSearchForTheRetainedMessageKeepsTheKeyComputedFromTheData() {
    RetainedLookup sent = new RetainedLookup("w-1", "r-1", "corr-1",
        List.of(new RetainedWait("token-2", PAID, COMPUTED, null, true)));

    assertEquals(sent, readBack(sent, RetainedLookup.class));
  }
}
