package dev.processplatform.run.worker.adapters.in.engine;

/**
 * O vencimento da espera por vaga de um marco
 * ({@code card.capacity-wait-expired.v1}, ADR 0043), como o sinal o leva ao
 * workflow; o {@code eventId} descarta o mesmo vencimento entregue de novo.
 */
public record CapacityExpiryInput(String eventId, String milestone,
    String columnId) {
}
