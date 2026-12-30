import { ServiceRefusal } from '../service-refusal';
import type {
  IncidentCause,
  IncidentRecord,
  JsonObject,
  ResolutionKind,
  RunRecord,
} from './records';

export const BAD_REQUEST = 400;

export const CONFLICT = 409;

export const UNPROCESSABLE = 422;

const ALLOWED_BY_CAUSE: Readonly<
  Record<IncidentCause, readonly ResolutionKind[]>
> = {
  'task-expired': ['retry', 'skip', 'confirm', 'reassign'],
  'capacity-expired': ['retry', 'skip'],
  'child-failed': ['retry', 'skip', 'confirm'],
  'activity-failed': ['retry', 'skip', 'confirm'],
  'uncertain-effect': ['confirm', 'retry'],
  'unhandled-error': ['confirm'],
  'cycle-limit': ['retry'],
  'repetition-input': ['retry'],
};

/** O responsável que a reatribuição pede: `anyone` sem `id`, pessoa e papel com `id`. */
export interface ResolutionAssignee {
  readonly kind: 'person' | 'role' | 'anyone';
  readonly id?: string | null;
}

/** A exceção de quem conclui sem a conferência por API. */
export interface CheckOverride {
  readonly justification: string;
}

/** O pedido de resolução, no formato do `ResolutionBody` do `run`. */
export interface ResolutionRequest {
  readonly kind: ResolutionKind;
  readonly exit?: string | null;
  readonly values?: JsonObject | null;
  readonly assignee?: ResolutionAssignee | null;
  readonly note?: string | null;
  readonly override?: CheckOverride | null;
}

/** As resoluções que o serviço aceita agora: as da causa, enquanto o incidente espera; nenhuma depois. */
export function allowedResolutionsOf(
  incident: IncidentRecord,
): readonly ResolutionKind[] {
  if (incident.state !== 'open') {
    return [];
  }
  const allowed = ALLOWED_BY_CAUSE[incident.cause];
  return incident.acceptsFailure ? [...allowed, 'fail'] : allowed;
}

interface Refusal {
  readonly status: number;
  readonly code: string;
  readonly message: string;
}

export function refuse({ status, code, message }: Refusal): never {
  throw new ServiceRefusal({ status, code, message });
}

function invalidInput(message: string): never {
  refuse({ status: BAD_REQUEST, code: 'invalid_input', message });
}

/** A execução encerrada, em cancelamento, pausada ou com a pausa pedida não recebe resolução. */
export function requireRunAccepts(run: RunRecord): void {
  if (run.lifecycle === 'closed') {
    refuse({
      status: CONFLICT,
      code: 'run_closed',
      message: 'A execução já foi encerrada.',
    });
  }
  if (run.lifecycle === 'cancelling') {
    refuse({
      status: CONFLICT,
      code: 'run_closed',
      message: 'A execução está sendo cancelada.',
    });
  }
  if (run.lifecycle === 'paused' || run.pending?.kind === 'pause') {
    refuse({
      status: CONFLICT,
      code: 'run_paused',
      message: 'A execução está pausada.',
    });
  }
}

function sendsFile(
  { fields }: IncidentRecord,
  { values }: ResolutionRequest,
): boolean {
  return fields.some(
    ({ id, type }) => type === 'file' && (values?.[id] ?? null) !== null,
  );
}

/**
 * O que a API confere sem o desenho: o `skip` e o `confirm` da etapa que escolhe pedem uma das saídas, as outras
 * resoluções não levam saída, só o `confirm` leva valores e só o `reassign` leva responsável.
 */
export function requireFits(
  incident: IncidentRecord,
  request: ResolutionRequest,
) {
  const { kind, exit } = request;
  const chooses =
    (kind === 'skip' || kind === 'confirm') && incident.choices.length > 0;
  const hasExit = exit !== undefined && exit !== null;
  if (chooses && !hasExit) {
    invalidInput('Escolha a saída da etapa.');
  }
  if (chooses && !incident.choices.some((choice) => choice.id === exit)) {
    invalidInput('A etapa não tem essa saída.');
  }
  if (!chooses && hasExit) {
    invalidInput('Essa resolução não escolhe saída.');
  }
  const hasValues = Object.keys(request.values ?? {}).length > 0;
  if (kind !== 'confirm' && hasValues) {
    invalidInput('Só a confirmação leva valores.');
  }
  if (incident.cause === 'unhandled-error' && hasValues) {
    invalidInput('A confirmação do erro sem captura não leva valores.');
  }
  if (sendsFile(incident, request)) {
    invalidInput(
      'A confirmação não recebe arquivo. Repita a etapa para reabrir a tarefa e enviar o arquivo nela.',
    );
  }
  if (kind !== 'reassign' && request.assignee) {
    invalidInput('Só a reatribuição leva responsável.');
  }
}
