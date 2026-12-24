package dev.processplatform.run.core.domain.port.out;

import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import io.smallrye.mutiny.Uni;

/** Entrega um sinal difundido ao motor de uma execução. */
public interface SignalDelivery {

  /**
   * Entrega o sinal à execução e diz se ela o recebeu: a que já terminou não
   * muda nada, e a repetição da mesma entrega é aplicada uma vez.
   */
  Uni<Boolean> deliver(RunId run, SignalBroadcast broadcast);
}
