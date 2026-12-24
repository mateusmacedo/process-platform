package dev.processplatform.run.worker.adapters.in.engine;

/**
 * A escalação que a execução filha manda à mãe no momento do lançamento, pelo
 * sinal {@code childEscalated}: a filha, a posição entre as escalações dela,
 * a partir de 1, e a escalação.
 */
public record ChildEscalation(String childRunId, int sequence,
    RunView.EscalationView escalation) {
}
