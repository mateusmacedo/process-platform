import type { JsonObject } from '../execution/records';
import type { CandidateRecord } from '../execution/task-candidates';
import { ServiceRefusal } from '../service-refusal';

const BAD_REQUEST = 400;
const HIGHEST_PRIORITY = 0;
const LOWEST_PRIORITY = 10;
const MAX_CANDIDATES = 20;

/** Os tipos de candidato que levam `id`; qualquer membro (`anyone`) não leva. */
const KINDS_WITH_ID = ['person', 'role', 'group', 'position', 'unit'] as const;

function refuseInput(message: string): never {
  throw new ServiceRefusal({
    status: BAD_REQUEST,
    code: 'invalid_input',
    message,
  });
}

/** Lê um candidato do corpo, com as recusas do `task` ao tipo desconhecido e ao `id` que falta ou sobra. */
function candidateOf(value: unknown): CandidateRecord {
  const fields = (value ?? {}) as JsonObject;
  const id =
    typeof fields.id === 'string' && fields.id.trim() !== '' ? fields.id : null;
  if (fields.kind === 'anyone') {
    if (id !== null) {
      refuseInput('A tarefa de qualquer membro não leva id.');
    }
    return { kind: 'anyone', id: null };
  }
  const kind = KINDS_WITH_ID.find((known) => known === fields.kind);
  if (kind === undefined) {
    refuseInput('Informe um tipo de candidato conhecido.');
  }
  if (id === null) {
    refuseInput(
      'Informe o id da pessoa, do papel, do grupo, do cargo ou da unidade.',
    );
  }
  return { kind, id };
}

/** Lê a lista de candidatos do corpo: de 1 a 20, com qualquer membro só sozinho; o corpo sem a lista recusa. */
export function candidatesAskedOf(body: unknown): readonly CandidateRecord[] {
  const { candidates } = (body ?? {}) as JsonObject;
  const sized =
    Array.isArray(candidates) &&
    candidates.length > 0 &&
    candidates.length <= MAX_CANDIDATES;
  if (!sized) {
    refuseInput(`Informe de 1 a ${MAX_CANDIDATES} candidatos.`);
  }
  const asked = candidates.map((candidate) => candidateOf(candidate));
  const anyone = asked.filter(({ kind }) => kind === 'anyone');
  if (anyone.length > 0 && anyone.length < asked.length) {
    refuseInput('Qualquer membro não vem junto de outro candidato.');
  }
  return asked;
}

/** Lê a prioridade do corpo; a ausente ou fora da escala recusa, como no `task`. */
export function priorityAskedOf(body: unknown): number {
  const { priority } = (body ?? {}) as JsonObject;
  const known =
    typeof priority === 'number' &&
    Number.isInteger(priority) &&
    priority >= HIGHEST_PRIORITY &&
    priority <= LOWEST_PRIORITY;
  if (!known) {
    refuseInput('Informe a prioridade, de 0 a 10.');
  }
  return priority;
}
