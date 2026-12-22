package dev.processplatform.integration.consumer.adapters.out.queue;

import static dev.processplatform.integration.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;

class SqsDeliveryQueueTest {

  private static final DeliveryAttempt ATTEMPT = new DeliveryAttempt(
      new WorkspaceId("w-1"), new WebhookId("sub-1"),
      new DeliveryId("1765972800000-dlv1"), 0,
      Instant.parse("2026-12-17T12:00:00Z"));
  private static final String QUEUE = "https://sqs.local/000000000000/deliveries";

  @Test
  @SuppressWarnings("unchecked")
  void sendsTheEncodedAttemptToTheConfiguredQueue() {
    SqsAsyncClient sqs = mock(SqsAsyncClient.class);
    when(sqs.sendMessage(any(Consumer.class))).thenReturn(
        CompletableFuture
            .completedFuture(SendMessageResponse.builder().build()));
    SqsDeliveryQueue queue = new SqsDeliveryQueue(sqs, QUEUE);

    queue.publish(ATTEMPT).await().indefinitely();

    @SuppressWarnings("rawtypes")
    ArgumentCaptor<Consumer> captor = ArgumentCaptor.forClass(Consumer.class);
    verify(sqs).sendMessage(captor.capture());
    SendMessageRequest.Builder builder = SendMessageRequest.builder();
    captor.getValue().accept(builder);
    SendMessageRequest request = builder.build();
    assertEquals(QUEUE, request.queueUrl());
    assertEquals(DeliveryMessages.encode(ATTEMPT), request.messageBody());
  }

  @Test
  @SuppressWarnings("unchecked")
  void failsWhenTheQueueRefusesTheMessage() {
    SqsAsyncClient sqs = mock(SqsAsyncClient.class);
    when(sqs.sendMessage(any(Consumer.class))).thenReturn(
        CompletableFuture.failedFuture(new IllegalStateException("fila")));
    SqsDeliveryQueue queue = new SqsDeliveryQueue(sqs, QUEUE);

    var pending = queue.publish(ATTEMPT);
    assertThrows(RuntimeException.class, () -> awaitResult(pending));
  }

}
