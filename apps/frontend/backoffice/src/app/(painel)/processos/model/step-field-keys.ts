import {
  isDataKey,
  STEP_DATA_KEYS,
  suggestDataKey,
  uniqueDataKey,
} from '@/shared/process/data-keys';
import { fieldKeys, subfieldKeys } from '@/shared/process/field-keys';
import type { StepField } from '@/shared/process/fields';

/** Onde as chaves valem: os campos de uma etapa ou os subcampos de um grupo. */
export interface KeyScope {
  readonly keysOf: (
    fields: readonly StepField[],
  ) => ReadonlyMap<string, string>;
  readonly reserved: readonly string[];
}

const STEP_SCOPE: KeyScope = { keysOf: fieldKeys, reserved: STEP_DATA_KEYS };

export const GROUP_SCOPE: KeyScope = { keysOf: subfieldKeys, reserved: [] };

/**
 * A chave de cada campo que tem nome ou chave escrita, pelo id do campo.
 *
 * WHY: a chave do campo sem nome é a posição dele, e o motor nunca a lê, porque ele não pode ser publicado. Na conta,
 * ela tomaria a chave de um vizinho enquanto o campo espera um nome, e a troca ficaria gravada no vizinho.
 */
export function lastingKeys(
  fields: readonly StepField[],
  scope: KeyScope = STEP_SCOPE,
): ReadonlyMap<string, string> {
  return scope.keysOf(
    fields.filter(
      ({ label, key }) => label.trim() !== '' || isDataKey(key?.trim()),
    ),
  );
}

export interface KeepKeysParams {
  readonly fields: readonly StepField[];
  /** A chave que cada campo precisa manter, pelo id do campo. */
  readonly previous: ReadonlyMap<string, string>;
  /** Sem ele, os campos de uma etapa. */
  readonly scope?: KeyScope;
}

/**
 * Os campos, cada um lido pela chave que tinha antes da mudança.
 *
 * WHY: a chave que o painel sugere depende da ordem (o segundo campo com a mesma sugestão ganha `_2`), e a expressão
 * que cita a chave passaria a ler outro campo, sem erro. A chave que mudaria fica escrita no campo. É um campo por vez,
 * recalculando a lista, porque escrever uma chave pode mudar a sugerida dos campos seguintes.
 */
export function withKeptKeys({
  fields,
  previous,
  scope,
}: KeepKeysParams): readonly StepField[] {
  let kept = fields;
  for (const { id } of fields) {
    const key = previous.get(id);
    if (key !== undefined && lastingKeys(kept, scope).get(id) !== key) {
      kept = kept.map((field) => (field.id === id ? { ...field, key } : field));
    }
  }
  return kept;
}

export interface RenamedFieldParams {
  readonly before: readonly StepField[];
  /** Os mesmos campos, com o nome novo em um deles. */
  readonly after: readonly StepField[];
  readonly fieldId: string;
  /** Sem ele, os campos de uma etapa. */
  readonly scope?: KeyScope;
}

/**
 * Os campos depois de um deles mudar de nome, com a chave dos outros como estava.
 *
 * WHY: a chave repetida fica com quem vem antes na lista. O nome novo que sugere a chave de um campo de baixo a tomaria,
 * e escrevê-la no campo de baixo não a devolveria; por isso quem mudou de nome é que recebe outra chave.
 */
export function withRenamedField({
  before,
  after,
  fieldId,
  scope = STEP_SCOPE,
}: RenamedFieldParams): readonly StepField[] {
  const previous = new Map(lastingKeys(before, scope));
  previous.delete(fieldId);
  const taken = new Set([...scope.reserved, ...previous.values()]);
  const wanted = lastingKeys(after, scope).get(fieldId);
  if (wanted === undefined || !taken.has(wanted)) {
    return withKeptKeys({ fields: after, previous, scope });
  }
  const fields = after.map((field) =>
    field.id === fieldId
      ? {
          ...field,
          key: uniqueDataKey({ base: suggestDataKey(field.label), taken }),
        }
      : field,
  );
  return withKeptKeys({ fields, previous, scope });
}
