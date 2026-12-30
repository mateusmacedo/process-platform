import {
  EMPTY,
  type FieldValue,
  filled,
  INVALID,
  type Reading,
  readFile,
  readScalar,
} from './field-reading';
import {
  type DataValue,
  type FieldEntry,
  type FieldInputValue,
  fieldKey,
  isTextList,
  type RefusedValues,
  type StepField,
  type ValidateValuesParams,
  type ValuesCheck,
} from './fields';
import { readGroup } from './group-rows';
import { readListLines } from './item-values';

/** As linhas da lista; o texto avulso vale como uma linha só, e o que não é texto fica de fora. */
function linesOf(value: FieldInputValue): readonly string[] | null {
  if (typeof value === 'string') {
    return [value];
  }
  return isTextList(value) ? value : null;
}

function readList(params: FieldValue): Reading {
  const { field, value } = params;
  if (value === undefined) {
    return EMPTY;
  }
  const lines = linesOf(value);
  if (lines === null || field.itemType === undefined) {
    return INVALID;
  }
  const reading = readListLines({ itemType: field.itemType, lines });
  if (reading.state === 'filled') {
    return filled({ text: reading.text, data: reading.data });
  }
  return reading.state === 'empty' ? EMPTY : INVALID;
}

function readValue(params: FieldValue): Reading {
  const { field } = params;
  if (field.type === 'group') {
    return readGroup(params);
  }
  if (field.type === 'file') {
    return readFile(params);
  }
  return field.type === 'list' ? readList(params) : readScalar(params);
}

/**
 * A resposta de um campo visível como a regra de exibição a lê: `undefined` sem valor ou com valor que o tipo não
 * aceita. A caixa sem toque ou desmarcada responde `false`, mesmo obrigatória.
 */
export function readAnswer(params: FieldValue): DataValue | undefined {
  const { field, value } = params;
  if (field.type === 'checkbox') {
    return value === undefined || value === false
      ? false
      : readValue(params).data;
  }
  return readValue(params).data;
}

interface Outcome {
  readonly entries: FieldEntry[];
  readonly data: Record<string, DataValue>;
  readonly missing: string[];
  readonly invalid: string[];
}

interface FieldOutcome {
  readonly field: StepField;
  readonly reading: Reading;
  /** Nome do valor em `data`. */
  readonly name: string;
  readonly outcome: Outcome;
}

/** Guarda a leitura de um campo; a linha de grupo recusada entra pelo rótulo dela, e não pelo do grupo. */
function collect(params: FieldOutcome): void {
  const { field, reading, name, outcome } = params;
  if (reading.problems !== undefined) {
    for (const problem of reading.problems) {
      const absent =
        problem.kind === 'missing' || problem.kind === 'hidden-only';
      const list = absent ? 'missing' : 'invalid';
      outcome[list].push(problem.label);
    }
  } else if (reading.state === 'filled') {
    outcome.entries.push({ label: field.label, value: reading.text });
    if (reading.data !== undefined) {
      outcome.data[name] = reading.data;
    }
  } else if (reading.state === 'invalid') {
    outcome.invalid.push(field.label);
  } else if (field.required) {
    outcome.missing.push(field.label);
  }
}

/**
 * Confere os valores preenchidos contra os campos da etapa. Aceita quando todo obrigatório tem valor e nenhum valor
 * foge do tipo: número finito, data `AAAA-MM-DD` do calendário, opção da lista, caixa marcada quando obrigatória, na
 * lista de valores, até 100 itens do tipo dela (a linha em branco não vai) e, no grupo, até 50 linhas com os
 * subcampos conferidos um a um. Valor de campo que a etapa não tem é ignorado.
 *
 * WHY: `hasOwn` evita ler `constructor` e afins do protótipo quando o id do campo coincide com eles.
 */
export function validateValues(params: ValidateValuesParams): ValuesCheck {
  const { fields = [], values = {}, keyOf = fieldKey } = params;
  const outcome: Outcome = { entries: [], data: {}, missing: [], invalid: [] };
  for (const field of fields) {
    const value = Object.hasOwn(values, field.id)
      ? values[field.id]
      : undefined;
    const reading = readValue({ field, value, keyOf });
    collect({ field, reading, name: keyOf(field), outcome });
  }
  const { entries, data, missing, invalid } = outcome;
  if (missing.length > 0 || invalid.length > 0) {
    return { ok: false, missing, invalid };
  }
  return { ok: true, entries, data };
}

/** O que a pessoa precisa corrigir: primeiro o que falta e, sem falta, o que foi recusado. */
export function refusedValuesText(refused: RefusedValues): string {
  if (refused.missing.length > 0) {
    return `Preencha: ${refused.missing.join(', ')}.`;
  }
  return `Confira o valor de: ${refused.invalid.join(', ')}.`;
}
