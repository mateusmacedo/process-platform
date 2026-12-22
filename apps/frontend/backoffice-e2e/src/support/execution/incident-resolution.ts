import { applyResolution } from './incident-resolution-effects';
import {
  allowedResolutionsOf,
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
  world.record({
    run,
    type: 'run.incident-resolution-requested.v1',
    body: requestedBody(incident, request),
  });
  world.saveIncident({ ...incident, state: 'resolved' });
  applyResolution({ world, run: world.run(runId), incident, request });
  return {
    incidentId,
    kind: request.kind,
    requestedAt: new Date().toISOString(),
  };
}
