package dev.processplatform.integration.core.domain.port.out;

import dev.processplatform.integration.core.domain.model.InboundAcceptance;
import dev.processplatform.integration.core.domain.model.InboundIntake;
import io.smallrye.mutiny.Uni;

/**
 * Grava a mensagem de entrada aceita: a outbox e a recepção numa transação, de
 * forma idempotente pela chave do remetente.
 *
 * <p>
 * NOTE: na repetição com a mesma chave e a mesma carga, devolve o recibo já
 * gravado, sem gravar de novo. Com a mesma chave e outra carga, falha com
 * {@code idempotency_key_reused}.
 */
public interface InboundAcceptances {

  Uni<InboundAcceptance> accept(InboundIntake intake);
}
