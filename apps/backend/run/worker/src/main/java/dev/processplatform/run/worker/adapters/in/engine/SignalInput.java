package dev.processplatform.run.worker.adapters.in.engine;

/**
 * O sinal para a espera por evento, como o update {@code signal} o leva ao
 * workflow ({@code run.signal-requested.v1}, ADR 0043): {@code signalId} é a
 * {@code Idempotency-Key} do pedido e o id do update, que o Temporal
 * deduplica; {@code deliveryId} é o {@code eventId} da mensagem que o trouxe
 * e a causa do passo seguinte; a ativação é a ficha do interpretador.
 */
public record SignalInput(String signalId, String deliveryId,
    String activationId, String eventName) {
  public static final String RUN_CLOSED = "run_closed";
  public static final String ACTIVATION_NOT_WAITING = "activation_not_waiting";
}
