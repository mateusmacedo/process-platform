import type { FieldInputValue, FieldValues } from '@/shared/process/fields';
import { isRecord } from '@/shared/process/stored-values';

/** Uma linha da lista: o texto, ou o número como texto. */
function lineOf(item: unknown): string | undefined {
  if (typeof item === 'string') {
    return item;
  }
  return typeof item === 'number' ? String(item) : undefined;
}

/** As linhas da lista de valores; `undefined` quando algum item não é texto nem número. */
function linesOf(items: readonly unknown[]): string[] | undefined {
  const lines: string[] = [];
  for (const item of items) {
    const line = lineOf(item);
    if (line === undefined) {
      return undefined;
    }
    lines.push(line);
  }
  return lines;
}

function initialOf(initial: unknown): FieldInputValue | undefined {
  if (typeof initial === 'boolean') {
    return initial;
  }
  if (Array.isArray(initial)) {
    return linesOf(initial);
  }
  return lineOf(initial);
}

/**
 * Lê os valores com que os campos começam (`initialValues`), como a simulação do `process` e a tarefa do `task` os
 * devolvem: pelo id do campo, o texto, a marca ou as linhas da lista de valores; um número vira o texto dele, e o que
 * não é nenhum deles fica de fora.
 */
export function toFieldValues(value: unknown): FieldValues {
  const values: Record<string, FieldInputValue> = {};
  if (!isRecord(value)) {
    return values;
  }
  for (const [id, initial] of Object.entries(value)) {
    const read = initialOf(initial);
    if (read !== undefined) {
      values[id] = read;
    }
  }
  return values;
}
