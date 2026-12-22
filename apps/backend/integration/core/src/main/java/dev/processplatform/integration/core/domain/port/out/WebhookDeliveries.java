package dev.processplatform.integration.core.domain.port.out;

import java.time.Instant;
import java.util.List;

import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryPage;
import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * As entregas de uma inscrição. Quem cria e executa as tentativas é a função de
 * entrega do
 * `integration-consumer`
 * (ADR 0048); aqui há a leitura e o reenvio.
 *
 * <p>
 * NOTE: {@code find} devolve {@code null} quando a entrega não existe na
 * inscrição.
 */
public interface WebhookDeliveries {

  /**
   * Uma página das entregas, das mais novas; {@code cursor} vazio é a primeira.
   */
  Uni<DeliveryPage> page(WorkspaceId workspace, WebhookId webhook,
      String cursor, int limit);

  Uni<WebhookDelivery> find(WorkspaceId workspace, WebhookId webhook,
      DeliveryId id);

  /**
   * Reagenda a entrega, se nenhuma tentativa dela estiver pendente ou em
   * andamento. A condição é verificada na escrita, então dois reenvios
   * simultâneos não passam juntos.
   */
  Uni<Void> reschedule(WebhookDelivery redelivery,
      IdempotencyReceipt receipt);

  /**
   * Grava a entrega nova se a chave ainda não existir. Devolve {@code false}
   * quando a entrega já estava gravada, o que é o caso de um evento repetido.
   */
  Uni<Boolean> createIfAbsent(WebhookDelivery delivery);

  /**
   * Troca a entrega pela versão nova, se ela ainda estiver como o
   * {@code expected}
   * (estado, contagem de tentativas e instante). Devolve {@code false} quando
   * outra
   * invocação já mexeu nela.
   */
  Uni<Boolean> replace(WebhookDelivery expected, WebhookDelivery next);

  /**
   * As entregas abertas com a próxima tentativa até {@code now}, das mais
   * antigas. É o índice que a varredura lê, e ele vale para todos os workspaces.
   */
  Uni<List<WebhookDelivery>> due(Instant now, int limit);
}
