import type { Ajv2020, ValidateFunction } from 'ajv/dist/2020.js';
import {
  ACTIVITIES_DIR,
  type ContractFile,
  type ContractProblem,
  parseContractFile,
  type Refusal,
} from './contract-sources.js';
import { explain } from './example-check.js';
import {
  type CompiledSchema,
  compile,
  isJsonObject,
  type JsonObject,
} from './schema-check.js';

export interface ActivitiesCheck {
  /** O meta-esquema e as entradas, como lidos de `activities/`. */
  readonly files: readonly ContractFile[];
  readonly ajv: Ajv2020;
}

export interface ActivitiesReport {
  readonly problems: readonly ContractProblem[];
  readonly entries: number;
}

/** O que a conferência lê de uma entrada que o meta-esquema aceitou. */
interface ActivityEntry {
  readonly name: string;
  readonly version: number;
  readonly timeoutSeconds: number;
  readonly heartbeatSeconds: number;
  readonly input: JsonObject;
  readonly output: JsonObject;
}

interface EntryCheck {
  readonly file: ContractFile;
  readonly ajv: Ajv2020;
  readonly validate: ValidateFunction<ActivityEntry>;
}

interface EntryName {
  readonly name: string;
  readonly version: number;
}

interface LocatedEntry {
  readonly path: string;
  readonly entry: ActivityEntry;
}

interface NamedEntry extends LocatedEntry {
  readonly expected: EntryName;
}

interface FieldsCheck extends LocatedEntry {
  readonly ajv: Ajv2020;
}

interface MetaSchemaRequest {
  readonly file: ContractFile;
  readonly ajv: Ajv2020;
}

export const META_SCHEMA_PATH = `${ACTIVITIES_DIR}/activity-type.schema.json`;
const ENTRY_FILE =
  /^activities\/(?<name>[a-z][a-z0-9-]*(?:\.[a-z][a-z0-9-]*)+)\.v(?<version>[1-9]\d*)\.json$/;

/**
 * Confere o catálogo de atividades: o meta-esquema compila no Ajv e cada
 * entrada tem o nome do arquivo igual a `<name>.v<version>`, passa no
 * meta-esquema, tem o heartbeat menor que o prazo e esquemas de entrada e de
 * saída que o Ajv compila no modo estrito.
 */
export function checkActivities(check: ActivitiesCheck): ActivitiesReport {
  const meta = check.files.find((file) => file.path === META_SCHEMA_PATH);
  if (meta === undefined) {
    return {
      problems: [{ path: META_SCHEMA_PATH, message: 'meta-esquema ausente' }],
      entries: 0,
    };
  }
  const metaSchema = compileMetaSchema({ file: meta, ajv: check.ajv });
  if (!metaSchema.ok) {
    return { problems: [metaSchema.problem], entries: 0 };
  }
  const validate = entryValidator(metaSchema);
  const entries = check.files.filter((file) => file !== meta);
  const problems: ContractProblem[] = [];
  if (entries.length === 0) {
    problems.push({
      path: ACTIVITIES_DIR,
      message: 'nenhuma entrada do catálogo encontrada',
    });
  }
  for (const file of entries) {
    problems.push(...checkEntry({ file, ajv: check.ajv, validate }));
  }
  return { problems, entries: entries.length };
}

function compileMetaSchema(
  request: MetaSchemaRequest,
): CompiledSchema | Refusal {
  const parsed = parseContractFile(request.file);
  if (!parsed.ok) {
    return parsed;
  }
  if (!isJsonObject(parsed.value)) {
    return {
      ok: false,
      problem: {
        path: request.file.path,
        message: 'o meta-esquema não é um objeto JSON',
      },
    };
  }
  return compile({
    ajv: request.ajv,
    path: request.file.path,
    schema: parsed.value,
  });
}

/**
 * WHY: o meta-esquema exige cada campo que `ActivityEntry` lê, com o tipo
 * dele; a entrada que ele aceita tem essa forma.
 */
function entryValidator(
  metaSchema: CompiledSchema,
): ValidateFunction<ActivityEntry> {
  return metaSchema.validate as ValidateFunction<ActivityEntry>;
}

function checkEntry(check: EntryCheck): ContractProblem[] {
  const path = check.file.path;
  const expected = entryNameOf(path);
  if (expected === undefined) {
    return [
      {
        path,
        message: `nome fora do padrão ${ACTIVITIES_DIR}/<nome>.v<n>.json`,
      },
    ];
  }
  const parsed = parseContractFile(check.file);
  if (!parsed.ok) {
    return [parsed.problem];
  }
  const entry = parsed.value;
  if (!check.validate(entry)) {
    return [
      {
        path,
        message: `entrada recusada pelo meta-esquema: ${explain(check.validate.errors)}`,
      },
    ];
  }
  return [
    ...checkName({ path, entry, expected }),
    ...checkHeartbeat({ path, entry }),
    ...checkFields({ path, entry, ajv: check.ajv }),
  ];
}

function entryNameOf(path: string): EntryName | undefined {
  const groups = ENTRY_FILE.exec(path)?.groups;
  const name = groups?.name;
  const version = groups?.version;
  if (name === undefined || version === undefined) {
    return undefined;
  }
  return { name, version: Number(version) };
}

function checkName(named: NamedEntry): ContractProblem[] {
  const { path, entry, expected } = named;
  if (entry.name === expected.name && entry.version === expected.version) {
    return [];
  }
  return [
    {
      path,
      message: `name e version precisam ser ${expected.name} e ${expected.version}, como o nome do arquivo`,
    },
  ];
}

function checkHeartbeat(located: LocatedEntry): ContractProblem[] {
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
