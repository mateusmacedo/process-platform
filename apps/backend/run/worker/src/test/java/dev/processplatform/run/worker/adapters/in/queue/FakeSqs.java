package dev.processplatform.run.worker.adapters.in.queue;

import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.DeleteMessageResponse;
import software.amazon.awssdk.services.sqs.model.GetQueueAttributesRequest;
import software.amazon.awssdk.services.sqs.model.GetQueueAttributesResponse;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse;
import software.amazon.awssdk.services.sqs.model.SqsException;

/**
 * Fila SQS em memória para o driver: cada recebimento devolve o próximo lote
 * programado ou, sem lote, fica em espera como o long polling, até ser
 * cancelado. Os testes esperam o n-ésimo recebimento para saber que o lote
 * anterior terminou.
 */
final class FakeSqs implements SqsAsyncClient {

  private static final long WAIT_SECONDS = 5;

  private final Queue<CompletableFuture<ReceiveMessageResponse>> batches = new ConcurrentLinkedQueue<>();
  private final Semaphore receiveCalls = new Semaphore(0);
  final List<ReceiveMessageRequest> receives = new CopyOnWriteArrayList<>();
  final List<CompletableFuture<ReceiveMessageResponse>> waiting = new CopyOnWriteArrayList<>();
  final List<String> deleted = new CopyOnWriteArrayList<>();
  int visibilitySeconds = 60;

  void willReceive(Message... messages) {
    batches.add(CompletableFuture.completedFuture(
        ReceiveMessageResponse.builder().messages(messages).build()));
  }

  void willFailToReceive() {
    batches.add(CompletableFuture.failedFuture(
        SqsException.builder().message("fila fora do ar").build()));
  }

  void awaitReceives(int count) throws InterruptedException {
    if (!receiveCalls.tryAcquire(count, WAIT_SECONDS, TimeUnit.SECONDS)) {
      throw new AssertionError("O driver não chegou ao recebimento " + count);
    }
  }

  @Override
  public CompletableFuture<ReceiveMessageResponse> receiveMessage(
      ReceiveMessageRequest request) {
    receives.add(request);
    CompletableFuture<ReceiveMessageResponse> next = batches.poll();
    if (next == null) {
      next = new CompletableFuture<>();
      waiting.add(next);
    }
    receiveCalls.release();
    return next;
  }

  @Override
  public CompletableFuture<DeleteMessageResponse> deleteMessage(
      DeleteMessageRequest request) {
    deleted.add(request.receiptHandle());
    return CompletableFuture
        .completedFuture(DeleteMessageResponse.builder().build());
  }

  @Override
  public CompletableFuture<GetQueueAttributesResponse> getQueueAttributes(
      GetQueueAttributesRequest request) {
    return CompletableFuture.completedFuture(GetQueueAttributesResponse
        .builder().attributes(Map.of(QueueAttributeName.VISIBILITY_TIMEOUT,
            String.valueOf(visibilitySeconds)))
        .build());
  }

  @Override
  public String serviceName() {
    return "sqs";
  }

  /** Como o cliente de verdade, fechar encerra os recebimentos em espera. */
  @Override
  public void close() {
    waiting.forEach(receive -> receive.cancel(true));
    batches.clear();
  }
}
