package dev.processplatform.outbox;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.mockito.ArgumentCaptor;

import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemResponse;
import software.amazon.awssdk.services.eventbridge.EventBridgeAsyncClient;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequest;
import software.amazon.awssdk.services.eventbridge.model.PutEventsRequestEntry;
import software.amazon.awssdk.services.eventbridge.model.PutEventsResponse;
import software.amazon.awssdk.services.eventbridge.model.PutEventsResultEntry;

/**
 * WHY: só os clientes de baixo nível do DynamoDB e do EventBridge são
 * simulados.
 */
final class MockedClients {

  private static final Duration PATIENCE = Duration.ofSeconds(5);

  final DynamoDbAsyncClient dynamo = mock(DynamoDbAsyncClient.class);
  final EventBridgeAsyncClient events = mock(EventBridgeAsyncClient.class);

  OutboxPublisher publisher() {
    return new OutboxPublisher(dynamo, events, Samples.SETTINGS,
        Samples.CLOCK);
  }

  static <T> T await(Uni<T> pending) {
    return pending.await().atMost(PATIENCE);
  }

  void busAccepts() {
    when(events.putEvents(any(PutEventsRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(PutEventsResponse
            .builder().failedEntryCount(0).entries(
                PutEventsResultEntry.builder().eventId("bus-1").build())
            .build()));
  }

  void busAnswersWithoutTheCount() {
    when(events.putEvents(any(PutEventsRequest.class))).thenReturn(
        CompletableFuture.completedFuture(PutEventsResponse.builder().build()));
  }

  void busRefusesTheEntry() {
    when(events.putEvents(any(PutEventsRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(PutEventsResponse
            .builder().failedEntryCount(1)
            .entries(PutEventsResultEntry.builder()
                .errorCode("InternalFailure").errorMessage("try again")
                .build())
            .build()));
  }

  void busFails() {
    when(events.putEvents(any(PutEventsRequest.class))).thenReturn(
        CompletableFuture.failedFuture(new IllegalStateException("down")));
  }

  void tableAcceptsUpdates() {
    when(dynamo.updateItem(any(UpdateItemRequest.class)))
        .thenReturn(CompletableFuture
            .completedFuture(UpdateItemResponse.builder().build()));
  }

  void tableFindsTheItemAlreadySettled() {
    when(dynamo.updateItem(any(UpdateItemRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(
            ConditionalCheckFailedException.builder().message("settled")
                .build()));
  }

  PutEventsRequestEntry entry() {
    ArgumentCaptor<PutEventsRequest> sent = ArgumentCaptor
        .forClass(PutEventsRequest.class);
    verify(events).putEvents(sent.capture());
    return sent.getValue().entries().get(0);
  }

  void nothingWasPublished() {
    verify(events, never()).putEvents(any(PutEventsRequest.class));
  }

  UpdateItemRequest update() {
    ArgumentCaptor<UpdateItemRequest> sent = ArgumentCaptor
        .forClass(UpdateItemRequest.class);
    verify(dynamo).updateItem(sent.capture());
    return sent.getValue();
  }

  List<ScanRequest> scans() {
    ArgumentCaptor<ScanRequest> sent = ArgumentCaptor
        .forClass(ScanRequest.class);
    verify(dynamo, atLeastOnce()).scan(sent.capture());
    return sent.getAllValues();
  }
}
