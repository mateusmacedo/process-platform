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
    Map<String, Object> values, String note, String exception,
    List<String> uncheckedFields) {

  public static final String COMPLETE = "complete";
  public static final String CHOOSE = "choose";
  public static final String RAISE = "raise";

  /** A decisão sem campo que passou sem conferência. */
  public DecisionInput(String eventId, String taskId, String activationId,
      String step, String action, List<String> exits,
      Map<String, Object> values, String note, String exception) {
    this(eventId, taskId, activationId, step, action, exits, values, note,
        exception, List.of());
  }

  /** O histórico anterior à conferência não traz os campos. */
  public DecisionInput {
    uncheckedFields = uncheckedFields == null
        ? List.of()
        : List.copyOf(uncheckedFields);
  }
}
