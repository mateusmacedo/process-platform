import type { Ajv2020 } from 'ajv/dist/2020.js';
import {
  type CatalogEntry,
  type CatalogReport,
  checkCatalog,
  type LocatedEntry,
} from './catalog-check.js';
import {
  ACTIVITIES_DIR,
  type ContractFile,
  type ContractProblem,
} from './contract-sources.js';
import { compile, type JsonObject } from './schema-check.js';

export interface ActivitiesCheck {
  /** O meta-esquema e as entradas, como lidos de `activities/`. */
  readonly files: readonly ContractFile[];
  readonly ajv: Ajv2020;
}

/** O que a conferência lê de uma entrada que o meta-esquema aceitou. */
interface ActivityEntry extends CatalogEntry {
  readonly timeoutSeconds: number;
  readonly heartbeatSeconds: number;
  readonly input: JsonObject;
  readonly output: JsonObject;
}

interface FieldsCheck extends LocatedEntry<ActivityEntry> {
  readonly ajv: Ajv2020;
}

export const META_SCHEMA_PATH = `${ACTIVITIES_DIR}/activity-type.schema.json`;
const ENTRY_FILE =
  /^activities\/(?<name>[a-z][a-z0-9-]*(?:\.[a-z][a-z0-9-]*)+)\.v(?<version>[1-9]\d*)\.json$/;

/**
 * Confere o catálogo de atividades: além do que vale para todo catálogo, o
 * heartbeat menor que o prazo e os esquemas de entrada e de saída que o Ajv
 * compila no modo estrito.
 */
export function checkActivities(check: ActivitiesCheck): CatalogReport {
  return checkCatalog<ActivityEntry>({
    dir: ACTIVITIES_DIR,
    metaSchemaPath: META_SCHEMA_PATH,
    entryFile: ENTRY_FILE,
    files: check.files,
    ajv: check.ajv,
    checkDetails: (located) => [
      ...checkHeartbeat(located),
      ...checkFields({ ...located, ajv: check.ajv }),
    ],
  });
}

function checkHeartbeat(
  located: LocatedEntry<ActivityEntry>,
): ContractProblem[] {
  if (located.entry.heartbeatSeconds < located.entry.timeoutSeconds) {
    return [];
  }
  return [
    {
      path: located.path,
      message: 'heartbeatSeconds precisa ser menor que timeoutSeconds',
    },
  ];
}

function checkFields(check: FieldsCheck): ContractProblem[] {
  const parts = { input: check.entry.input, output: check.entry.output };
  const problems: ContractProblem[] = [];
  for (const [part, schema] of Object.entries(parts)) {
    const compiled = compile({ ajv: check.ajv, path: check.path, schema });
    if (!compiled.ok) {
      problems.push({
        path: check.path,
        message: `${part}: ${compiled.problem.message}`,
      });
    }
  }
  return problems;
}
