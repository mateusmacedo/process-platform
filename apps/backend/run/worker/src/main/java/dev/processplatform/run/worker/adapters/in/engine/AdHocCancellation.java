package dev.processplatform.run.worker.adapters.in.engine;

/**
 * O cancelamento de uma tarefa avulsa aberta, como o update
 * {@code cancelAdHocActivity} o leva ao workflow
 * ({@code run.ad-hoc-activity-cancel-requested.v1}, ADR 0043), com os mesmos
 * identificadores do {@link AdHocOpening}.
 */
public record AdHocCancellation(String requestId, String deliveryId,
    String activationId) {
}
