import { isRecord } from '@/shared/process/stored-values';

import { listOf } from './access-contract';
import type {
  SchemaConversion,
  SchemaOmission,
} from './schema-conversion-contract';

function toOmission(value: unknown): SchemaOmission | null {
  if (!isRecord(value)) {
    return null;
  }
  const { code, path, message } = value;
  if (
    typeof code !== 'string' ||
    typeof path !== 'string' ||
    typeof message !== 'string'
  ) {
    return null;
  }
  return { code, path, message };
}

/**
 * A conversão de um arquivo JSON Schema; `null` quando a resposta não é a do contrato.
 *
 * WHY: uma omissão que não se lê recusa a resposta inteira, porque a pessoa decide pela lista do que ficou de fora e
 * uma lista incompleta a enganaria.
 */
export function toSchemaConversion(value: unknown): SchemaConversion | null {
  if (!isRecord(value)) {
    return null;
  }
  const { structure, collection, description } = value;
  if (!isRecord(structure) || typeof collection !== 'boolean') {
    return null;
  }
  const omissions = listOf(value.omissions, toOmission);
  if (omissions === null) {
    return null;
  }
  return {
    structure,
    collection,
    description: typeof description === 'string' ? description : null,
    omissions,
  };
}
