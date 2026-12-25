package dev.processplatform.run.core.domain.port.out;

import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.RunId;
import io.smallrye.mutiny.Uni;

/** Entrega uma mensagem do processo ao motor de uma execução. */
public interface MessageDelivery {

  /**
   * Entrega a mensagem à ativação que ela endereça e diz o que o motor fez. A
   * repetição da mesma mensagem na mesma ativação é aplicada uma vez e recebe
   * o mesmo veredito.
   */
  Uni<MessageVerdict> deliver(RunId run, AddressedMessage message);
}
