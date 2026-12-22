package dev.processplatform.run.worker.adapters.in.engine;

/**
 * A janela de encerramento que uma rodada confere, de {@code since}
 * (inclusive) a {@code until} (exclusive), em ISO-8601, e a correlação das
 * correções, que é o id da rodada.
 */
public record ReconcileWindow(String since, String until,
    String correlationId) {
}
