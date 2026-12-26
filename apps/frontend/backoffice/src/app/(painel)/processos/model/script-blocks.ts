import type { FieldType } from '@/shared/process/fields';

import type { BlockKind } from './blocks';

/** O único formato de script que a plataforma executa (ADR 0019). */
export const CEL_SCRIPT_FORMAT = 'text/x-cel';

/** Os tipos que o resultado de um script pode ter, iguais aos que o serviço aceita. */
const RESULT_TYPES: ReadonlySet<FieldType> = new Set([
  'text',
  'number',
  'date',
  'choice',
  'checkbox',
]);

export function isScriptResult(type: FieldType): boolean {
  return RESULT_TYPES.has(type);
}

/**
 * Tipos em que os campos do bloco são os resultados de um cálculo: todos são obrigatórios, aparecem sempre e nascem do
 * script, sem regra de exibição nem valor inicial.
 */
export function returnsResults(kind: BlockKind): boolean {
  return kind === 'script-task';
}
