package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;

import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;

/**
 * A tarefa avulsa que quem conduz a execução pediu, como o update
 * {@code openAdHocActivity} a leva ao workflow
 * ({@code run.ad-hoc-activity-requested.v1}, ADR 0043): {@code requestId} é a
 * {@code Idempotency-Key} do pedido e o id do update, que o Temporal
 * deduplica, e {@code deliveryId}, o {@code eventId} da mensagem que o trouxe
 * e a causa do passo seguinte.
 *
 * <p>
 * NOTE: {@code instructions} e {@code dueAt} ({@code AAAA-MM-DDTHH:MM:SSZ})
 * podem faltar ({@code null}); a lista de candidatos vazia é de ninguém.
 */
public record AdHocOpening(String requestId, String deliveryId, String name,
    String instructions, String dueAt, List<AssigneeView> candidates) {

  public AdHocOpening {
    candidates = List.copyOf(candidates);
  }
}
