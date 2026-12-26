import { GROUP_KINDS } from '@/shared/api/access-contract';
import type { StepField } from '@/shared/process/fields';
import {
  isFilledText,
  isRecord,
  knownOption,
} from '@/shared/process/stored-values';
import type {
  Assignee,
  AssigneeKind,
  Branch,
  CalledProcess,
  DataMapping,
  StepCandidate,
  StepCandidateKind,
} from './blocks';
import { ABSENT, DROPPED, kept, type Reading } from './draft-reading';
import { readStepFields } from './step-field-reading';

function isBranch(value: unknown): value is Branch {
  if (typeof value !== 'object' || value === null) {
    return false;
  }
  const branch: { id?: unknown; label?: unknown } = value;
  return typeof branch.id === 'string' && typeof branch.label === 'string';
}

export function readBranches(value: unknown): Reading<readonly Branch[]> {
  if (value === undefined) {
    return ABSENT;
  }
  if (!Array.isArray(value)) {
    return DROPPED;
  }
  const branches = value.filter(isBranch);
  return { value: branches, adjusted: branches.length !== value.length };
}

function toMapping(value: unknown): DataMapping | null {
  if (
    !isRecord(value) ||
    typeof value.id !== 'string' ||
    value.id === '' ||
    typeof value.key !== 'string' ||
    typeof value.expression !== 'string'
  ) {
    return null;
  }
  return { id: value.id, key: value.key, expression: value.expression };
}

/** Entradas ou saídas de dados: sai o que não dá para editar, e o que ainda está incompleto fica para a validação. */
export function readMappings(value: unknown): Reading<readonly DataMapping[]> {
  if (value === undefined) {
    return ABSENT;
  }
  if (!Array.isArray(value)) {
    return DROPPED;
  }
  const ids = new Set<string>();
  const mappings: DataMapping[] = [];
  for (const item of value) {
    const mapping = toMapping(item);
    if (mapping !== null && !ids.has(mapping.id)) {
      ids.add(mapping.id);
      mappings.push(mapping);
    }
  }
  return { value: mappings, adjusted: mappings.length !== value.length };
}

/** Campos a preencher: sai o que não dá para editar, e o campo ainda incompleto fica para a validação apontar. */
export function readFields(value: unknown): Reading<readonly StepField[]> {
  if (value === undefined) {
    return ABSENT;
  }
  if (!Array.isArray(value)) {
    return DROPPED;
  }
  const fields = readStepFields(value);
  return { value: fields, adjusted: fields.length !== value.length };
}

const ASSIGNEE_KINDS: readonly AssigneeKind[] = [
  'role',
  'person',
  'card-assignee',
];

function isAssigneeKind(value: unknown): value is AssigneeKind {
  return (
    typeof value === 'string' &&
    (ASSIGNEE_KINDS as readonly string[]).includes(value)
  );
}

interface ChosenAssigneeParams {
  readonly kind: Exclude<AssigneeKind, 'card-assignee'>;
  readonly id: unknown;
}

/** O papel ou a pessoa, com o id quando ele é texto com conteúdo; sem ele, a escolha ainda está por fazer. */
function readChosenAssignee(params: ChosenAssigneeParams): Reading<Assignee> {
  const { kind, id } = params;
  if (isFilledText(id)) {
    return kept({ kind, id });
  }
  return { value: { kind }, adjusted: id !== undefined };
}

/**
 * O responsável como a tela o monta: o papel ou a pessoa, com o id escolhido ou ainda sem ele, e o responsável do
 * cartão, sem id. A forma desconhecida sai, e o id que a forma não aceita também.
 */
export function readAssignee(value: unknown): Reading<Assignee> {
  if (value === undefined) {
    return ABSENT;
  }
  if (!isRecord(value) || !isAssigneeKind(value.kind)) {
    return DROPPED;
  }
  if (value.kind !== 'card-assignee') {
    return readChosenAssignee({ kind: value.kind, id: value.id });
  }
  const assignee: Assignee = { kind: value.kind };
  return { value: assignee, adjusted: value.id !== undefined };
}

const CANDIDATE_KINDS: readonly StepCandidateKind[] = [
  ...ASSIGNEE_KINDS,
  ...GROUP_KINDS,
];

/** NOTE: a regra que ainda não diz quem é fica, para quem desenha terminar; a validação do serviço a aponta. */
function toCandidate(value: unknown): StepCandidate | null {
  if (!isRecord(value)) {
    return null;
  }
  const { id, expression, sameUnitAs } = value;
  const kind = knownOption({ value: value.kind, options: CANDIDATE_KINDS });
  if (kind === 'card-assignee') {
    return { kind };
  }
  const candidate = {
    ...(isFilledText(id) ? { id } : {}),
    ...(typeof expression === 'string' ? { expression } : {}),
    ...(typeof sameUnitAs === 'string' ? { sameUnitAs } : {}),
  };
  return kind === undefined || Object.keys(candidate).length === 0
    ? null
    : { kind, ...candidate };
}

/**
 * Os candidatos da tarefa, sem os que a tela não entende.
 *
 * WHY: o que não é uma lista vira a lista vazia, e não a falta do campo: sem o campo, a tarefa abriria a qualquer
 * membro do espaço sem ninguém ter escolhido isso, e a lista vazia não publica.
 */
export function readCandidates(
  value: unknown,
): Reading<readonly StepCandidate[]> {
  if (value === undefined) {
    return ABSENT;
  }
  if (!Array.isArray(value)) {
    return { value: [], adjusted: true };
  }
  const candidates = value.flatMap((item) => toCandidate(item) ?? []);
  return { value: candidates, adjusted: candidates.length !== value.length };
}

/** A versão que o subprocesso chama: o processo, o nome dele e o número da versão; o que não tiver os três sai. */
export function readCalled(value: unknown): Reading<CalledProcess> {
  if (value === undefined) {
    return ABSENT;
  }
  if (!isRecord(value)) {
    return DROPPED;
  }
  const { definitionId, name, version } = value;
  if (
    typeof definitionId !== 'string' ||
    definitionId === '' ||
    typeof name !== 'string' ||
    typeof version !== 'number' ||
    !Number.isInteger(version) ||
    version < 1
  ) {
    return DROPPED;
  }
  return kept({ definitionId, name, version });
}

interface DefaultBranchParams {
  readonly value: unknown;
  readonly branches: readonly Branch[] | undefined;
}

export function readDefaultBranch(
  params: DefaultBranchParams,
): Reading<string> {
  const { value, branches } = params;
  if (value === undefined) {
    return ABSENT;
  }
  const exists = (branches ?? []).some((branch) => branch.id === value);
  return exists && typeof value === 'string' ? kept(value) : DROPPED;
}
