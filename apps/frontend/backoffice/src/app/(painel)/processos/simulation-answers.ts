import {
  refusedValuesText,
  validateValues,
} from '@/shared/process/field-validation';
import {
  type FieldInputValue,
  type FieldValues,
  isRowList,
  type StepField,
} from '@/shared/process/fields';
import { isFileReference } from '@/shared/process/file-reference';
import { filledGroupRows } from '@/shared/process/group-rows';
import { filledLines } from '@/shared/process/item-values';

/**
 * O valor que vai na resposta; `undefined` quando ele fica de fora (o texto apagado, ou a lista ou o grupo sem linha
 * preenchida).
 */
function filledValue(value: FieldInputValue): FieldInputValue | undefined {
  if (typeof value === 'boolean' || isFileReference(value)) {
    return value;
  }
  if (typeof value === 'string') {
    return value === '' ? undefined : value;
  }
  const items = isRowList(value) ? filledGroupRows(value) : filledLines(value);
  return items.length === 0 ? undefined : items;
}

/**
 * Só os campos com valor: o texto apagado fica de fora, a marca da caixa, desmarcada ou não, vai sempre, e a lista de
 * valores e o grupo vão sem as linhas em branco, que o processo recusaria.
 */
export function filledValues(values: FieldValues): FieldValues {
  const filled: Record<string, FieldInputValue> = {};
  for (const [id, value] of Object.entries(values)) {
    const kept = filledValue(value);
    if (kept !== undefined) {
      filled[id] = kept;
    }
  }
  return filled;
}

interface WithoutHiddenParams {
  readonly values: FieldValues;
  readonly fields: readonly StepField[];
  readonly visible: readonly StepField[];
}

/** Os valores sem os dos campos que a regra de exibição oculta. */
export function withoutHidden(params: WithoutHiddenParams): FieldValues {
  const { values, fields, visible } = params;
  const shown = new Set(visible.map((field) => field.id));
  const hidden = new Set(
    fields.filter((field) => !shown.has(field.id)).map((field) => field.id),
  );
  return Object.fromEntries(
    Object.entries(values).filter(([id]) => !hidden.has(id)),
  );
}

export interface GroupsProblemParams {
  /** Os campos que aparecem. */
  readonly fields: readonly StepField[];
  readonly values: FieldValues;
}

/**
 * O que falta ou está errado nas linhas dos grupos; `undefined` sem problema.
 *
 * WHY: a linha em branco não vai na resposta, e o servidor numera só as que recebe; a recusa dele apontaria outra linha.
 */
export function groupsProblem(params: GroupsProblemParams): string | undefined {
  const { fields, values } = params;
  const groups = fields.filter((field) => field.type === 'group');
  const check = validateValues({ fields: groups, values });
  return check.ok ? undefined : refusedValuesText(check);
}

/** A observação digitada; vazia ou só com espaços, não vai na resposta. */
export function noteOf(text: string): string | undefined {
  const trimmed = text.trim();
  return trimmed === '' ? undefined : trimmed;
}
