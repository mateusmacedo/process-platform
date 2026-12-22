package dev.processplatform.run.worker.adapters.in.engine;

/**
 * A resposta do {@code board} a um marco ({@code card.milestone-applied.v1}),
 * como o sinal a leva ao workflow: moveu o cartão ({@code applied}) ou recusou
 * ({@code refused}), com o motivo. O {@code eventId} descarta a mesma
 * resposta entregue de novo.
 */
public record MilestoneAnswer(String eventId, String milestone, String result,
    String columnId, String reason) {

  public static final String REFUSED = "refused";
}
