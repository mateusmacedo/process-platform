package dev.processplatform.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/** O {@code traceparent} do item na mensagem publicada. */
class TracedPublicationTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private final MockedClients clients = new MockedClients();
  private final OutboxPublisher publisher = clients.publisher();

  @Test
  void publishesTheContextStoredInTheItem() throws Exception {
    assertEquals(InMemoryTraces.ORIGIN,
        publishedParent(InMemoryTraces.ORIGIN));
  }

  @Test
  void publishesTheFactWithoutAnInvalidContext() throws Exception {
    assertEquals("", publishedParent("lixo"));
  }

  @Test
  void publishesTheFactOfAnItemWrittenWithoutContext() throws Exception {
    assertFalse(Samples.pending(Samples.start())
        .containsKey(TraceParent.FIELD));
    assertEquals("", publishedParent(null));
  }

  private String publishedParent(String stored) throws Exception {
    clients.busAccepts();
    clients.tableAcceptsUpdates();
    Map<String, AttributeValue> item = new HashMap<>(
        Samples.pending(Samples.start()));
    if (stored != null) {
      item.put(TraceParent.FIELD, AttributeValue.fromS(stored));
    }

    assertEquals(Publication.PUBLISHED,
        MockedClients.await(publisher.publish(item)));

    return JSON.readTree(clients.entry().detail())
        .path(TraceParent.FIELD).asText();
  }
}
