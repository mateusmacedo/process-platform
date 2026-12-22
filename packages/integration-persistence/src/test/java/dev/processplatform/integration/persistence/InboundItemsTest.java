package dev.processplatform.integration.persistence;

import static dev.processplatform.integration.core.application.service.Scenario.NOW;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.InboundReception;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class InboundItemsTest {

  @Test
  void receptionRoundTripsKindAndSummary() {
    InboundReception reception = new InboundReception(NOW, "order-1",
        InboundReception.Outcome.ACCEPTED, null, InboundKind.CREATE_CARD,
        "Novo contato");

    Map<String, AttributeValue> item = InboundItems.reception("p", "s",
        reception);

    assertEquals(reception, InboundItems.toReception(item));
  }

  @Test
  void oldReceptionWithoutKindOrSummaryReadsWithoutThem() {
    Map<String, AttributeValue> item = new HashMap<>(InboundItems.reception(
        "p", "s", new InboundReception(NOW, "order-1",
            InboundReception.Outcome.REJECTED, "Campo inválido.")));
    item.remove("kind");
    item.remove("summary");

    InboundReception read = InboundItems.toReception(item);

    assertNull(read.kind());
    assertNull(read.summary());
    assertEquals("Campo inválido.", read.reason());
  }

  @Test
  void receptionWithoutKindStoresNoKindAttribute() {
    Map<String, AttributeValue> item = InboundItems.reception("p", "s",
        new InboundReception(NOW, "order-1",
            InboundReception.Outcome.ACCEPTED, null));

    assertFalse(item.containsKey("kind"));
    assertFalse(item.containsKey("summary"));
  }
}
