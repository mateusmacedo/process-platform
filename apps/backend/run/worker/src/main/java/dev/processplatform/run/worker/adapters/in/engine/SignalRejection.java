package dev.processplatform.run.worker.adapters.in.engine;

/**
 * O sinal aceito pelo update que o interpretador recusou na hora de aplicar,
 * porque outro passo, que veio antes dele, já tinha fechado a espera
 * ({@code run.signal-rejected.v1}); a causa é o {@code eventId} da mensagem
 * que o trouxe.
 */
public record SignalRejection(String workspaceId, String runId,
    String activationId, String eventName, String signalId, String reason,
    String cause, String correlationId) {
}
