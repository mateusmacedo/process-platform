import { checkedValuesOf, refuseValue } from './field-checks';
import { applyResolution } from './incident-resolution-effects';
import {
  allowedResolutionsOf,
  BAD_REQUEST,
  CONFLICT,
  type ResolutionRequest,
  refuse,
  requireFits,
  requireRunAccepts,
  UNPROCESSABLE,
} from './incident-resolution-rules';
import type { IncidentRecord, JsonObject, ResolutionKind } from './records';
import type { ExecutionWorld } from './world';

/** O recibo da resolução, como o `run` o devolve com `202`: o pedido gravado, a caminho do motor. */
export interface ResolutionReceipt {
  readonly incidentId: string;
  readonly kind: ResolutionKind;
  readonly requestedAt: string;
}

export interface ResolutionOrder {
  readonly world: ExecutionWorld;
  readonly runId: string;
  readonly incidentId: string;
  readonly request: ResolutionRequest;
}

function requestedBody(
  incident: IncidentRecord,
  request: ResolutionRequest,
): JsonObject {
  return {
    runId: incident.runId,
    incidentId: incident.incidentId,
    activationId: incident.activationId,
    kind: request.kind,
    ...(request.exit ? { exit: request.exit } : {}),
    values: { ...request.values },
    ...(request.assignee ? { assignee: { ...request.assignee } } : {}),
    ...(request.note ? { note: request.note } : {}),
  };
}

interface ConfirmedValues {
  readonly world: ExecutionWorld;
  readonly incident: IncidentRecord;
  readonly request: ResolutionRequest;
}

/**
 * A conferência dos valores confirmados: sem a exceção, a API que recusa ou não responde a um campo que bloqueia
 * barra o pedido; com a exceção, os campos barrados ficam no pedido gravado, e a exceção sem campo barrado é recusada.
 */
function barredFieldsOf({
  world,
  incident,
  request,
}: ConfirmedValues): JsonObject {
  const { values, override } = request;
  const barred: string[] = [];
  const notChecked: string[] = [];
  for (const { address, value, check } of checkedValuesOf({
    fields: incident.fields,
    values: values ?? {},
  })) {
    const result = world.fieldApi.check({ value, purpose: 'deciding' });
    const blocks =
      result === 'refused' ||
      (result === 'unavailable' && check.whenUnavailable === 'block');
    if (!blocks) {
      if (result === 'unavailable') {
        notChecked.push(address);
      }
      continue;
    }
    if (!override) {
      refuseValue({
        status: UNPROCESSABLE,
        code: 'field_check_refused',
        message: check.message,
        address,
      });
    }
    barred.push(address);
  }
  const unanswered = notChecked.length > 0 ? { notChecked } : {};
  if (!override) {
    return unanswered;
  }
  if (barred.length === 0) {
    refuse({
      status: BAD_REQUEST,
      code: 'invalid_input',
      message: 'Nenhum campo foi barrado pela conferência.',
    });
  }
  return {
    ...unanswered,
    override: { fields: barred, justification: override.justification },
  };
}

/**
 * A resolução pedida por uma pessoa, como o `run` a aceita, na ordem dele: a execução encerrada ou em cancelamento
 * (`run_closed`), pausada ou com a pausa pedida (`run_paused`), o incidente que não existe (`404`), o já resolvido
 * (`incident_resolved`), a resolução que a causa não permite (`resolution_not_allowed`) e o que não cabe no incidente
 * (`invalid_input`). Aceita, o pedido fica na linha do tempo e o motor simulado o aplica na hora.
 */
export function requestResolution(order: ResolutionOrder): ResolutionReceipt {
  const { world, runId, incidentId, request } = order;
  const run = world.run(runId);
  requireRunAccepts(run);
  const incident = world.incident({ runId, incidentId });
  if (incident.state !== 'open') {
    refuse({
      status: CONFLICT,
      code: 'incident_resolved',
      message: 'O incidente já foi resolvido.',
    });
  }
  if (!allowedResolutionsOf(incident).includes(request.kind)) {
    refuse({
      status: UNPROCESSABLE,
      code: 'resolution_not_allowed',
      message: 'O incidente não aceita essa resolução.',
    });
  }
  requireFits(incident, request);
  const barred = barredFieldsOf({ world, incident, request });
  world.record({
    run,
    type: 'run.incident-resolution-requested.v1',
    body: { ...requestedBody(incident, request), ...barred },
  });
  world.saveIncident({ ...incident, state: 'resolved' });
  applyResolution({ world, run: world.run(runId), incident, request });
  return {
    incidentId,
    kind: request.kind,
    requestedAt: new Date().toISOString(),
  };
}
