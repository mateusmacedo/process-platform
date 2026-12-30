package dev.processplatform.run.worker.adapters.in.engine;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.Map;

/**
 * A resolução de um incidente, como o update {@code resolveIncident} a leva
 * ao workflow ({@code run.incident-resolution-requested.v1}, ADR 0043):
 * {@code deliveryId} é o {@code eventId} da mensagem, o id do update e a
 * causa do passo seguinte.
 *
 * <p>
 * NOTE: {@code exit} só no {@code skip} e no {@code confirm} da etapa que
 * escolhe; {@code values} guarda o valor nulo, que o campo recusa;
 * {@code assigneeKind} e {@code assigneeId} faltam fora do {@code reassign}
 * e na reatribuição para qualquer membro; {@code note} pode faltar;
 * {@code uncheckedFields}, só no {@code confirm}, são os ids de campo e os
 * endereços de célula sem conferência ou que passaram por exceção.
 */
public record ResolutionInput(String deliveryId, String incidentId,
    String activationId, String kind, String exit, Map<String, Object> values,
    String assigneeKind, String assigneeId, String note,
    @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> uncheckedFields) {

  public static final String RETRY = "retry";
  public static final String SKIP = "skip";
  public static final String CONFIRM = "confirm";
  public static final String REASSIGN = "reassign";
  public static final String FAIL = "fail";

  public static final String RUN_CLOSED = "run_closed";
  public static final String RUN_PAUSED = "run_paused";
  public static final String INCIDENT_RESOLVED = "incident_resolved";
  public static final String INVALID_RESOLUTION = "invalid_resolution";

  /** O histórico anterior à conferência não traz o campo. */
  public ResolutionInput {
    uncheckedFields = uncheckedFields == null
        ? List.of()
        : List.copyOf(uncheckedFields);
  }

  /** A resolução com tudo conferido. */
  public ResolutionInput(String deliveryId, String incidentId,
      String activationId, String kind, String exit, Map<String, Object> values,
      String assigneeKind, String assigneeId, String note) {
    this(deliveryId, incidentId, activationId, kind, exit, values,
        assigneeKind, assigneeId, note, List.of());
  }
}
