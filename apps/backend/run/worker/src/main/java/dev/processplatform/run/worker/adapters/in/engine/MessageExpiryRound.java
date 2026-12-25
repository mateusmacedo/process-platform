package dev.processplatform.run.worker.adapters.in.engine;

/** Quantas mensagens a rodada apagou, para o Temporal guardar. */
public record MessageExpiryRound(int expired) {
}
