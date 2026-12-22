package dev.processplatform.integration.consumer.floci;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.DeliveryState;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;

/**
 * O destino recusado contra o Floci: a conferência de destino recusa o endereço
 * antes de qualquer conexão, e a recusa é terminal, sem nova tentativa. Sem o
 * receptor na lista local, o receptor do teste também não recebe nada.
 */
@Tag("floci")
class FlociDestinationFlowTest extends FlociDeliveryScenario {

  private FlociReceiver receiver;

  @BeforeEach
  void startReceiver() throws IOException {
    receiver = new FlociReceiver();
  }

  @AfterEach
  void stopReceiver() {
    receiver.close();
  }

  @Test
  void aMetadataAddressIsRefusedAsAFinalFailureWithoutAConnection()
      throws Exception {
    subscribe("http://169.254.169.254/latest/meta-data/");
    DeliveryAttempt attempt = deliverOnce(Set.of());

    WebhookDelivery refused = stateOf(attempt);
    assertEquals(DeliveryState.FAILED, refused.state());
    assertEquals("destino_recusado", refused.lastResponseSummary());
    assertNull(refused.lastStatusCode());
    assertTrue(dueFarAhead(attempt).isEmpty());
  }

  @Test
  void aLocalReceiverOutsideTheLocalListIsRefusedBeforeAnyCall()
      throws Exception {
    subscribe(receiver.url("/hook"));
    DeliveryAttempt attempt = deliverOnce(Set.of());

    WebhookDelivery refused = stateOf(attempt);
    assertEquals(DeliveryState.FAILED, refused.state());
    assertEquals("destino_recusado", refused.lastResponseSummary());
    assertTrue(receiver.requests().isEmpty());
  }
}
