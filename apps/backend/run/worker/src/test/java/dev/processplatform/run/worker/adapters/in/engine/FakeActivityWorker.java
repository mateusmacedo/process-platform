package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import io.temporal.failure.ApplicationFailure;

/**
 * O worker Go em memória (ADR 0044), para {@code http.request.v1},
 * {@code http.operation.v1} e {@code email.send.v1}: guarda cada pedido, na ordem, e responde com o
 * desfecho combinado (a saída e o resumo, a falha permanente com código e
 * mensagem ou o efeito incerto); sem desfecho combinado, {@code HTTP 201}.
 */
public final class FakeActivityWorker
    implements
      HttpRequestActivity,
      HttpOperationActivity,
      EmailSendActivity {

  private static final long WAIT_SECONDS = 10;

  private final BlockingQueue<Map<String, Object>> calls = new LinkedBlockingQueue<>();
  private final Queue<Supplier<Map<String, Object>>> outcomes = new ConcurrentLinkedQueue<>();
  private volatile CountDownLatch gate = new CountDownLatch(0);

  /** O próximo pedido conclui com a saída e o resumo do efeito. */
  public void answer(Map<String, Object> output, String summary) {
    outcomes.add(() -> Map.of("output", output, "effect",
        Map.of("summary", summary)));
  }

  /** O próximo pedido falha de vez, com o código e a mensagem. */
  public void failPermanently(String code, String message) {
    outcomes.add(() -> {
      throw ApplicationFailure.newNonRetryableFailure(message,
          ActivityFailures.FAILED, Map.of("code", code, "message", message));
    });
  }

  /** O próximo pedido sai e fica sem resposta (efeito incerto). */
  public void loseTheAnswer(String message) {
    outcomes.add(() -> {
      throw ApplicationFailure.newNonRetryableFailure(message,
          ActivityFailures.UNCERTAIN, Map.of("message", message));
    });
  }

  /** Segura os pedidos até {@link #release()}. */
  public void hold() {
    gate = new CountDownLatch(1);
  }

  public void release() {
    gate.countDown();
  }

  @Override
  public Map<String, Object> request(Map<String, Object> call) {
    return serve(call);
  }

  @Override
  public Map<String, Object> call(Map<String, Object> call) {
    return serve(call);
  }

  @Override
  public Map<String, Object> send(Map<String, Object> call) {
    return serve(call);
  }

  private Map<String, Object> serve(Map<String, Object> call) {
    calls.add(call);
    awaitGate();
    Supplier<Map<String, Object>> outcome = outcomes.poll();
    if (outcome == null) {
      return Map.of("output", Map.of("status", 201), "effect",
          Map.of("summary", "HTTP 201"));
    }
    return outcome.get();
  }

  /** O próximo pedido que o workflow agendou, na ordem. */
  public Map<String, Object> nextCall() {
    try {
      Map<String, Object> call = calls.poll(WAIT_SECONDS, TimeUnit.SECONDS);
      assertNotNull(call, "o workflow não agendou a atividade a tempo");
      return call;
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interrupted);
    }
  }

  /** Os pedidos que chegaram e o teste ainda não leu. */
  public List<Map<String, Object>> pendingCalls() {
    return List.copyOf(calls);
  }

  private void awaitGate() {
    try {
      gate.await(WAIT_SECONDS, TimeUnit.SECONDS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interrupted);
    }
  }
}
