package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;
import java.util.Map;

/**
 * A decisão de uma tarefa, como o update {@code decide} a leva ao workflow
 * ({@code task.decided.v1}): a ativação é a ficha do interpretador, e o
 * {@code eventId} da mensagem é o id do update e a causa do passo seguinte.
 *
 * <p>
 * NOTE: {@code values} guarda o valor nulo, que o campo recusa, como o
 * interpretador espera; {@code note} e {@code exception} podem faltar.
 */
public record DecisionInput(String eventId, String taskId,
    String activationId, String step, String action, List<String> exits,
    Map<String, Object> values, String note, String exception) {

  public static final String COMPLETE = "complete";
  public static final String CHOOSE = "choose";
  public static final String RAISE = "raise";
}
