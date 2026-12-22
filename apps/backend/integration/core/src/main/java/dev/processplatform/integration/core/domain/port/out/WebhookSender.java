package dev.processplatform.integration.core.domain.port.out;

import dev.processplatform.integration.core.domain.model.OutboundWebhook;
import dev.processplatform.integration.core.domain.model.SendResult;
import io.smallrye.mutiny.Uni;

/**
 * O envio HTTP de um webhook. O adaptador aplica a proteção de destino antes de
 * conectar e não segue redirecionamento (ADR 0048).
 *
 * <p>
 * NOTE: a falha de rede volta como {@link SendResult.Failed}, e a recusa do
 * destino como {@link SendResult.Refused}; a exceção fica para o que não é
 * resultado de envio.
 */
public interface WebhookSender {

  Uni<SendResult> send(OutboundWebhook request);
}
