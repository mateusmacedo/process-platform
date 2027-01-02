package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.CONFIG;
import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.RunSamples.RUN;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.run.core.domain.model.AppliedDelivery;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;

/** As entregas aplicadas que a execução arquivou na tabela. */
class DynamoAppliedDeliveriesTest {

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoAppliedDeliveries applied = new DynamoAppliedDeliveries(
      dynamo.client, CONFIG);

  private static AppliedDelivery message(String id) {
    return new AppliedDelivery(AppliedDelivery.Kind.MESSAGE, id,
        new MessageVerdict.Accepted(List.of("numero")));
  }

  private static AppliedDelivery broadcast(String id) {
    return new AppliedDelivery(AppliedDelivery.Kind.SIGNAL_BROADCAST, id, null);
  }

  private List<Map<String, AttributeValue>> writtenBy(
      List<AppliedDelivery> deliveries) {
    when(dynamo.client.putItem(any(PutItemRequest.class))).thenReturn(
        CompletableFuture.completedFuture(PutItemResponse.builder().build()));
    await(applied.keep(WORKSPACE, RUN, deliveries));
    ArgumentCaptor<PutItemRequest> sent = ArgumentCaptor
        .forClass(PutItemRequest.class);
    verify(dynamo.client, times(deliveries.size())).putItem(sent.capture());
    return sent.getAllValues().stream().map(PutItemRequest::item).toList();
  }

  private void answersTheGet(GetItemResponse response) {
    when(dynamo.client.getItem(any(GetItemRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(response));
  }

  @Test
  void keepsOneItemPerDeliveryInThePartitionOfTheArchive() {
    List<Map<String, AttributeValue>> items = writtenBy(
        List.of(broadcast("d-1"), message("m-1")));

    for (Map<String, AttributeValue> item : items) {
      assertEquals("WS#" + WORKSPACE.value() + "#RUN#r-1#APPLIED",
          item.get("pk").s());
      assertFalse(item.containsKey("expiresAt"));
    }
    assertTrue(items.getFirst().get("sk").s()
        .matches("SIGNAL_BROADCAST#[0-9a-f]{64}"));
    assertEquals("d-1", items.getFirst().get("deliveryId").s());
  }

  @Test
  void keepsALongIdInAShortKey() {
    Map<String, AttributeValue> item = writtenBy(
        List.of(broadcast("d".repeat(5_000)))).getFirst();

    assertTrue(item.get("sk").s().length() < 1_024);
  }

  @Test
  void findsTheDeliveryWithTheVerdictItHad() {
    Map<String, AttributeValue> item = writtenBy(List.of(message("m-1")))
        .getFirst();
    answersTheGet(GetItemResponse.builder().item(item).build());

    Optional<AppliedDelivery> found = await(applied.find(WORKSPACE, RUN,
        AppliedDelivery.Kind.MESSAGE, "m-1"));

    assertEquals(Optional.of(message("m-1")), found);
    ArgumentCaptor<GetItemRequest> asked = ArgumentCaptor
        .forClass(GetItemRequest.class);
    verify(dynamo.client).getItem(asked.capture());
    assertTrue(asked.getValue().consistentRead());
    assertEquals(item.get("sk"), asked.getValue().key().get("sk"));
  }

  @Test
  void findsNothingForTheDeliveryNeverKept() {
    answersTheGet(GetItemResponse.builder().build());

    assertEquals(Optional.empty(), await(applied.find(WORKSPACE, RUN,
        AppliedDelivery.Kind.REQUEST, "e-1")));
  }

  @Test
  void failsTheKeepingWhenOneWriteFails() {
    when(dynamo.client.putItem(any(PutItemRequest.class))).thenReturn(
        CompletableFuture.failedFuture(new IllegalStateException("fora")));

    Uni<?> keeping = applied.keep(WORKSPACE, RUN,
        List.of(broadcast("d-1")));
    assertThrows(RuntimeException.class, () -> await(keeping));
  }
}
