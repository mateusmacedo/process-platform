package dev.processplatform.run.worker.adapters.in.engine;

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
 * e na reatribuição para qualquer membro; {@code note} pode faltar.
 */
public record ResolutionInput(String deliveryId, String incidentId,
    String activationId, String kind, String exit, Map<String, Object> values,
    String assigneeKind, String assigneeId, String note) {

  public static final String RETRY = "retry";
  public static final String SKIP = "skip";
  public static final String CONFIRM = "confirm";
  public static final String REASSIGN = "reassign";
  public static final String FAIL = "fail";

  public static final String RUN_CLOSED = "run_closed";
  public static final String RUN_PAUSED = "run_paused";
  public static final String INCIDENT_RESOLVED = "incident_resolved";
  public static final String INVALID_RESOLUTION = "invalid_resolution";
}
