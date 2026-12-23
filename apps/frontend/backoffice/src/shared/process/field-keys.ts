import {
  isDataKey,
  STEP_DATA_KEYS,
  suggestDataKey,
  uniqueDataKey,
} from './data-keys';
import type { StepField } from './fields';

/** Palavra do nome provisório de um campo: "Campo 1", "Campo 2" e assim por diante. */
export const FIELD_PREFIX = 'Campo';

export interface StepFieldNameParams {
  readonly field: StepField;
  /** Posição do campo no bloco, a partir de 1. */
  readonly position: number;
}

/** Nome do campo na tela e nas mensagens: o que o usuário deu ou, sem nome, a posição dele na lista. */
export function stepFieldName(params: StepFieldNameParams): string {
  const { field, position } = params;
  return field.label.trim() || `${FIELD_PREFIX} ${position}`;
}

interface UniqueKeysParams {
  readonly fields: readonly StepField[];
  /** Chaves que nenhum campo pode usar. */
  readonly reserved: readonly string[];
}

/** A chave escrita, quando serve, ou a sugerida pelo nome, única na lista. */
function uniqueKeys(params: UniqueKeysParams): ReadonlyMap<string, string> {
  const { fields, reserved } = params;
  const keys = new Map<string, string>();
  const taken = new Set<string>(reserved);
  let position = 0;
  for (const field of fields) {
    position += 1;
    const written = field.key?.trim();
    const name = stepFieldName({ field, position });
    const base = isDataKey(written) ? written : suggestDataKey(name);
    const key = uniqueDataKey({ base, taken });
    taken.add(key);
    keys.set(field.id, key);
  }
  return keys;
}

/**
 * Chave de cada campo do bloco, pelo id do campo: a escrita ou, sem ela, a sugerida pelo nome, única no bloco. As
 * chaves que o motor preenche em toda etapa ficam reservadas. É a chave com que o `run` guarda os dados da etapa (a
 * mesma regra do `OfferedStep` da lib `process-graph`).
 */
export function fieldKeys(
  fields: readonly StepField[],
): ReadonlyMap<string, string> {
  return uniqueKeys({ fields, reserved: STEP_DATA_KEYS });
}

/**
 * A chave de cada subcampo de um grupo, pelo id: a mesma com que o `run` guarda as linhas.
 *
 * WHY: a linha do grupo não tem a saída nem o parecer da etapa, então os nomes reservados dela não valem aqui.
 */
export function subfieldKeys(
  fields: readonly StepField[],
): ReadonlyMap<string, string> {
  return uniqueKeys({ fields, reserved: [] });
}
