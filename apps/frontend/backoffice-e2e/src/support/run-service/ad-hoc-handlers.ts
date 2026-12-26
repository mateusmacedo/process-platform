import {
  type AdHocReceipt,
  cancelAdHoc,
  openAdHoc,
} from '../execution/ad-hoc-activities';
import type { CandidateRecord, JsonObject } from '../execution/records';
import type { ExecutionWorld } from '../execution/world';
import type {
  ServiceAnswer,
  ServiceHandlers,
  ServiceRequest,
} from '../service-types';

const ACCEPTED = 202;

type AdHocServiceRequest = ServiceRequest<ExecutionWorld>;

/** O corpo do pedido, que o contrato já conferiu. */
interface AdHocBody {
  readonly name: string;
  readonly instructions?: string | null;
  readonly dueAt?: string | null;
  readonly candidates?: readonly CandidateRecord[] | null;
}

function accepted(receipt: AdHocReceipt): ServiceAnswer {
  return { status: ACCEPTED, body: receipt };
}

function requestIdOf(world: ExecutionWorld): string {
  return `ad-hoc-request-${world.nextNumber()}`;
}

/** Pedir uma atividade avulsa: `202` com o recibo; as recusas saem do motor simulado, como as do sinal. */
function open({ world, params, body }: AdHocServiceRequest): ServiceAnswer {
  const asked = body as JsonObject & AdHocBody;
  return accepted(
    openAdHoc({
      world,
      runId: params.runId,
      requestId: requestIdOf(world),
      name: asked.name.trim(),
      instructions: asked.instructions ?? null,
      dueAt: asked.dueAt ?? null,
      candidates: asked.candidates ?? [],
    }),
  );
}

function cancel({ world, params }: AdHocServiceRequest): ServiceAnswer {
  return accepted(
    cancelAdHoc({
      world,
      runId: params.runId,
      requestId: requestIdOf(world),
      activationId: params.activationId,
    }),
  );
}

/** As atividades avulsas da execução, pelo caminho do contrato depois de `/v1/workspaces/{workspaceId}`. */
export const AD_HOC_HANDLERS: ServiceHandlers<ExecutionWorld> = {
  'post /runs/{runId}/ad-hoc-activities': open,
  'post /runs/{runId}/ad-hoc-activities/{activationId}/cancellations': cancel,
};
