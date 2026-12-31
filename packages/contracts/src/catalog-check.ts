import type { Ajv2020, ValidateFunction } from 'ajv/dist/2020.js';
import {
  type ContractFile,
  type ContractProblem,
  parseContractFile,
  type Refusal,
} from './contract-sources.js';
import { explain } from './example-check.js';
import { type CompiledSchema, compile, isJsonObject } from './schema-check.js';

/** O que toda entrada de catálogo tem: o nome e a versão do próprio arquivo. */
export interface CatalogEntry {
  readonly name: string;
  readonly version: number;
}

export interface LocatedEntry<Entry extends CatalogEntry> {
  readonly path: string;
  readonly entry: Entry;
}

export interface CatalogCheck<Entry extends CatalogEntry> {
  readonly dir: string;
  readonly metaSchemaPath: string;
  /** O nome do arquivo de uma entrada, com os grupos `name` e `version`. */
  readonly entryFile: RegExp;
  /** O meta-esquema e as entradas, como lidos da pasta do catálogo. */
  readonly files: readonly ContractFile[];
  readonly ajv: Ajv2020;
  /** O que só este catálogo confere na entrada que o meta-esquema aceitou. */
  readonly checkDetails: (located: LocatedEntry<Entry>) => ContractProblem[];
}

export interface CatalogReport {
  readonly problems: readonly ContractProblem[];
  readonly entries: number;
}

interface EntryCheck<Entry extends CatalogEntry> {
  readonly catalog: CatalogCheck<Entry>;
  readonly file: ContractFile;
  readonly validate: ValidateFunction<Entry>;
}

interface NamedEntry extends LocatedEntry<CatalogEntry> {
  readonly expected: CatalogEntry;
}

interface EntryPath {
  readonly path: string;
  readonly entryFile: RegExp;
}

interface MetaSchemaRequest {
  readonly file: ContractFile;
  readonly ajv: Ajv2020;
}

/**
 * Confere um catálogo versionado: o meta-esquema compila no Ajv, e cada entrada
 * tem o nome do arquivo igual a `<name>.v<version>`, passa no meta-esquema e
 * nas regras próprias do catálogo.
 */
export function checkCatalog<Entry extends CatalogEntry>(
  catalog: CatalogCheck<Entry>,
): CatalogReport {
  const meta = catalog.files.find(
    (file) => file.path === catalog.metaSchemaPath,
  );
  if (meta === undefined) {
    return {
      problems: [
        { path: catalog.metaSchemaPath, message: 'meta-esquema ausente' },
      ],
      entries: 0,
    };
  }
  const metaSchema = compileMetaSchema({ file: meta, ajv: catalog.ajv });
  if (!metaSchema.ok) {
    return { problems: [metaSchema.problem], entries: 0 };
  }
  const validate = entryValidator<Entry>(metaSchema);
  const entries = catalog.files.filter((file) => file !== meta);
  const problems: ContractProblem[] = [];
  if (entries.length === 0) {
    problems.push({
      path: catalog.dir,
      message: 'nenhuma entrada do catálogo encontrada',
    });
  }
  for (const file of entries) {
    problems.push(...checkEntry({ catalog, file, validate }));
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
 * WHY: o meta-esquema exige cada campo que o tipo da entrada lê, com o tipo
 * dele; a entrada que ele aceita tem essa forma.
 */
function entryValidator<Entry extends CatalogEntry>(
  metaSchema: CompiledSchema,
): ValidateFunction<Entry> {
  return metaSchema.validate as ValidateFunction<Entry>;
}

function checkEntry<Entry extends CatalogEntry>(
  check: EntryCheck<Entry>,
): ContractProblem[] {
  const { catalog, file, validate } = check;
  const path = file.path;
  const expected = entryNameOf({ path, entryFile: catalog.entryFile });
  if (expected === undefined) {
    return [
      {
        path,
        message: `nome fora do padrão ${catalog.dir}/<nome>.v<n>.json`,
      },
    ];
  }
  const parsed = parseContractFile(file);
  if (!parsed.ok) {
    return [parsed.problem];
  }
  const entry = parsed.value;
  if (!validate(entry)) {
    return [
      {
        path,
        message: `entrada recusada pelo meta-esquema: ${explain(validate.errors)}`,
      },
    ];
  }
  return [
    ...checkName({ path, entry, expected }),
    ...catalog.checkDetails({ path, entry }),
  ];
}

function entryNameOf(location: EntryPath): CatalogEntry | undefined {
  const groups = location.entryFile.exec(location.path)?.groups;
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
