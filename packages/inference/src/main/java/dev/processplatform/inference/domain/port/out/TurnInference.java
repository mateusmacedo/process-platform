package dev.processplatform.inference.domain.port.out;

import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.TurnRequest;
import io.smallrye.mutiny.Multi;

/**
 * Pede a um modelo uma volta com ferramentas.
 *
 * <p>
 * NOTE: o que o fornecedor faz de errado chega no
 * {@link InferenceEvent.TurnEnded}, e não como falha do {@code Multi}. Cada
 * chamada sai assim que fica completa. Cancelar a assinatura cancela a chamada
 * no fornecedor.
 */
public interface TurnInference {

  Multi<InferenceEvent> turn(TurnRequest request);

  /** O teto de custo da volta, em milionésimos de dólar, estimado por cima. */
  long maxCostMicros(TurnRequest request);
}
