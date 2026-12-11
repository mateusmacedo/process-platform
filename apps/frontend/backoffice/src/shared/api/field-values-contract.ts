import type { FieldValues } from '@/shared/process/fields';
import { isRecord } from '@/shared/process/stored-values';

/**
 * Lê os valores com que os campos começam (`initialValues`), como a simulação do `process` e a tarefa do `task` os
 * devolvem: pelo id do campo, o texto ou a marca; um número vira o texto dele, e o que não é nenhum dos três fica de
 * fora.
 */
export function toFieldValues(value: unknown): FieldValues {
  const values: Record<string, string | boolean> = {};
  if (!isRecord(value)) {
    return values;
  }
  for (const [id, initial] of Object.entries(value)) {
    if (typeof initial === 'string' || typeof initial === 'boolean') {
      values[id] = initial;
    } else if (typeof initial === 'number') {
      values[id] = String(initial);
    }
  }
  return values;
}
