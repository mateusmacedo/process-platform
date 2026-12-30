package dev.processplatform.assistance.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import io.smallrye.mutiny.subscription.Cancellable;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.ChangeMessageVisibilityRequest;
import software.amazon.awssdk.services.sqs.model.ChangeMessageVisibilityResponse;

class MessageVisibilityTest {

  private static final Duration SHORT = Duration.ofMillis(20);
  private static final Duration QUIET = SHORT.multipliedBy(5);
  private static final Duration PATIENCE = Duration.ofSeconds(5);

  private final List<ChangeMessageVisibilityRequest> asked = new CopyOnWriteArrayList<>();
  private final Semaphore renewals = new Semaphore(0);
  private boolean queueDown;

  @Test
  void hidesTheMessageForOneMinuteAtOnce() {
    keep(Duration.ofSeconds(20)).cancel();

    assertEquals(1, asked.size());
    assertEquals("receipt-1", asked.get(0).receiptHandle());
    assertEquals("http://queue", asked.get(0).queueUrl());
    assertEquals(60, asked.get(0).visibilityTimeout());
  }

  @Test
  void keepsRenewingUntilCancelled() throws InterruptedException {
    Cancellable renewing = keep(SHORT);

    awaitRequests(3);
    renewing.cancel();

    awaitQuiet();
  }

  @Test
  void goesOnWhenTheQueueRefusesTheRenewal() throws InterruptedException {
    queueDown = true;

    Cancellable renewing = assertDoesNotThrow(() -> keep(SHORT));

    awaitRequests(3);
    renewing.cancel();
  }

  private Cancellable keep(Duration renewal) {
    return new MessageVisibility(sqs(), "http://queue", renewal)
        .keep("receipt-1");
  }

  private void awaitRequests(int count) throws InterruptedException {
    assertTrue(
        renewals.tryAcquire(count, PATIENCE.toMillis(), TimeUnit.MILLISECONDS),
        "renewals: " + asked.size());
  }

  /**
   * NOTE: o pedido que já ia a caminho no cancelamento ainda chega; vale a
   * janela sem pedido nenhum.
   */
  private void awaitQuiet() throws InterruptedException {
    long limit = System.nanoTime() + PATIENCE.toNanos();
    while (renewals.tryAcquire(QUIET.toMillis(), TimeUnit.MILLISECONDS)) {
      assertTrue(System.nanoTime() < limit,
          "still renewing: " + asked.size());
    }
  }

  private SqsAsyncClient sqs() {
    return new SqsAsyncClient() {
      @Override
      public CompletableFuture<ChangeMessageVisibilityResponse> changeMessageVisibility(
          ChangeMessageVisibilityRequest request) {
        asked.add(request);
        renewals.release();
        return queueDown
            ? CompletableFuture.failedFuture(new IllegalStateException("down"))
            : CompletableFuture.completedFuture(
                ChangeMessageVisibilityResponse.builder().build());
      }

      @Override
      public String serviceName() {
        return "sqs";
      }

      @Override
      public void close() {
        throw new UnsupportedOperationException("o teste não fecha o cliente");
      }
    };
  }
}
