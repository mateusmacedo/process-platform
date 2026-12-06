import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { join, relative, sep } from 'node:path';
import type { ErrorObject, ValidateFunction } from 'ajv/dist/2020.js';
import { Ajv2020 } from 'ajv/dist/2020.js';

export interface ContractFile {
  readonly path: string;
  readonly text: string;
}

export interface ContractSources {
  readonly schemas: readonly ContractFile[];
  readonly examples: readonly ContractFile[];
}

export interface ContractProblem {
  readonly path: string;
  readonly message: string;
}

export interface CheckReport {
  readonly problems: readonly ContractProblem[];
  readonly schemas: number;
  readonly examples: number;
}

export interface CheckLog {
  readonly info: (line: string) => void;
  readonly error: (line: string) => void;
}

export interface MainOptions {
  readonly root: string;
  readonly log: CheckLog;
}

type ExampleKind = 'valid' | 'invalid';

type JsonObject = Record<string, unknown>;

interface Example {
  readonly file: ContractFile;
  readonly kind: ExampleKind;
}

interface Refusal {
  readonly ok: false;
  readonly problem: ContractProblem;
}

interface ParsedJson {
  readonly ok: true;
  readonly value: unknown;
}

interface CompiledSchema {
  readonly ok: true;
  readonly validate: ValidateFunction;
}

interface ExampleGrouping {
  readonly examples: readonly ContractFile[];
  readonly problems: ContractProblem[];
}

interface JsonLocation {
  readonly root: string;
  readonly dir: string;
}

interface SchemaCheck {
  readonly file: ContractFile;
  readonly message: string;
  readonly examples: readonly Example[];
  readonly ajv: Ajv2020;
}

interface IdentityCheck {
  readonly path: string;
  readonly message: string;
  readonly schema: JsonObject;
}

interface CompileRequest {
  readonly ajv: Ajv2020;
  readonly path: string;
  readonly schema: JsonObject;
}

interface ExamplesCheck {
  readonly check: SchemaCheck;
  readonly validate: ValidateFunction;
}

interface ExampleCheck {
  readonly example: Example;
  readonly validate: ValidateFunction;
}

const SCHEMAS_DIR = 'schemas';
const EXAMPLES_DIR = 'examples';
const EXAMPLE_KINDS: readonly ExampleKind[] = ['valid', 'invalid'];
const DRAFT_2020_12 = 'https://json-schema.org/draft/2020-12/schema';
const ID_PREFIX = 'urn:playground:contracts:';
const SCHEMA_FILE =
  /^schemas\/(?<message>[a-z][a-z0-9-]*(?:\.[a-z][a-z0-9-]*)+\.v[1-9][0-9]*)\.json$/;
const EXAMPLE_FILE =
  /^examples\/(?<message>[^/]+)\/(?<kind>valid|invalid)\/[^/]+\.json$/;
const ROOT_POINTER = '(raiz)';

// NOTE: `format` só anota, como no validador do Java; quem confere o formato é
// o `pattern` de cada campo, que os dois validadores aplicam do mesmo jeito.
export function createAjv(): Ajv2020 {
  return new Ajv2020({ strict: true, allErrors: true, validateFormats: false });
}

export function readContractSources(root: string): ContractSources {
  return {
    schemas: readJsonFiles({ root, dir: SCHEMAS_DIR }),
    examples: readJsonFiles({ root, dir: EXAMPLES_DIR }),
  };
}

export function checkContracts(sources: ContractSources): CheckReport {
  const problems: ContractProblem[] = [];
  const ajv = createAjv();
  const examplesByMessage = groupExamples({
    examples: sources.examples,
    problems,
  });
  const messages = new Set<string>();
  if (sources.schemas.length === 0) {
    problems.push({ path: SCHEMAS_DIR, message: 'nenhum esquema encontrado' });
  }
  for (const file of sources.schemas) {
    const message = SCHEMA_FILE.exec(file.path)?.groups?.message;
    if (message === undefined) {
      problems.push({
        path: file.path,
        message: 'nome fora do padrão schemas/<nome>.v<n>.json',
      });
      continue;
    }
    messages.add(message);
    const examples = examplesByMessage.get(message) ?? [];
    problems.push(...checkSchema({ file, message, examples, ajv }));
  }
  for (const message of examplesByMessage.keys()) {
    if (!messages.has(message)) {
      problems.push({
        path: `${EXAMPLES_DIR}/${message}`,
        message: `exemplos sem o esquema ${SCHEMAS_DIR}/${message}.json`,
      });
    }
  }
  return {
    problems,
    schemas: sources.schemas.length,
    examples: sources.examples.length,
  };
}

export function main(options: MainOptions): number {
  const report = checkContracts(readContractSources(options.root));
  for (const problem of report.problems) {
    options.log.error(`${problem.path}: ${problem.message}`);
  }
  if (report.problems.length > 0) {
    return 1;
  }
  options.log.info(
    `ok: ${report.schemas} esquemas e ${report.examples} exemplos conferidos`,
  );
  return 0;
}

function readJsonFiles(location: JsonLocation): ContractFile[] {
  const base = join(location.root, location.dir);
  if (!existsSync(base)) {
    return [];
  }
  const files: ContractFile[] = [];
  const entries = readdirSync(base, { recursive: true, withFileTypes: true });
  for (const entry of entries) {
    if (!entry.isFile()) {
      continue;
    }
    const absolute = join(entry.parentPath, entry.name);
    const path = relative(location.root, absolute).split(sep).join('/');
    files.push({ path, text: readFileSync(absolute, 'utf8') });
  }
  files.sort((left, right) => left.path.localeCompare(right.path));
  return files;
}

function groupExamples(grouping: ExampleGrouping): Map<string, Example[]> {
  const grouped = new Map<string, Example[]>();
  for (const file of grouping.examples) {
    const groups = EXAMPLE_FILE.exec(file.path)?.groups;
    const message = groups?.message;
    const kind = groups?.kind;
    if (message === undefined || !isExampleKind(kind)) {
      grouping.problems.push({
        path: file.path,
        message: 'exemplo fora de examples/<nome>.v<n>/valid|invalid/',
      });
      continue;
    }
    const sameMessage = grouped.get(message) ?? [];
    sameMessage.push({ file, kind });
    grouped.set(message, sameMessage);
  }
  return grouped;
}

function isExampleKind(kind: string | undefined): kind is ExampleKind {
  return kind === 'valid' || kind === 'invalid';
}

function checkSchema(check: SchemaCheck): ContractProblem[] {
  const path = check.file.path;
  const parsed = parse(check.file);
  if (!parsed.ok) {
    return [parsed.problem];
  }
  const schema = parsed.value;
  if (!isJsonObject(schema)) {
    return [{ path, message: 'o esquema não é um objeto JSON' }];
  }
  const identity = checkIdentity({ path, message: check.message, schema });
  if (identity.length > 0) {
    return identity;
  }
  const compiled = compile({ ajv: check.ajv, path, schema });
  if (!compiled.ok) {
    return [compiled.problem];
  }
  return checkExamples({ check, validate: compiled.validate });
}

function checkIdentity(check: IdentityCheck): ContractProblem[] {
  const problems: ContractProblem[] = [];
  if (check.schema.$schema !== DRAFT_2020_12) {
    problems.push({
      path: check.path,
      message: `$schema precisa ser ${DRAFT_2020_12}`,
    });
  }
  const expectedId = `${ID_PREFIX}${check.message}`;
  if (check.schema.$id !== expectedId) {
    problems.push({
      path: check.path,
      message: `$id precisa ser ${expectedId}`,
    });
  }
  if (typeConstOf(check.schema) !== check.message) {
    problems.push({
      path: check.path,
      message: `properties.type.const precisa ser ${check.message}`,
    });
  }
  return problems;
}

function typeConstOf(schema: JsonObject): unknown {
  const properties = schema.properties;
  if (!isJsonObject(properties)) {
    return undefined;
  }
  const type = properties.type;
  if (!isJsonObject(type)) {
    return undefined;
  }
  return type.const;
}

function compile(request: CompileRequest): CompiledSchema | Refusal {
  try {
    return { ok: true, validate: request.ajv.compile(request.schema) };
  } catch (error) {
    return {
      ok: false,
      problem: {
        path: request.path,
        message: `esquema inválido: ${reasonOf(error)}`,
      },
    };
  }
}

function checkExamples(input: ExamplesCheck): ContractProblem[] {
  const { check, validate } = input;
  const problems: ContractProblem[] = [];
  for (const kind of EXAMPLE_KINDS) {
    const hasKind = check.examples.some((example) => example.kind === kind);
    if (!hasKind) {
      problems.push({
        path: check.file.path,
        message: `falta ao menos um exemplo em examples/${check.message}/${kind}/`,
      });
    }
  }
  for (const example of check.examples) {
    const problem = checkExample({ example, validate });
    if (problem !== undefined) {
      problems.push(problem);
    }
  }
  return problems;
}

function checkExample(input: ExampleCheck): ContractProblem | undefined {
  const { example, validate } = input;
  const parsed = parse(example.file);
  if (!parsed.ok) {
    return parsed.problem;
  }
  const accepted = validate(parsed.value);
  if (example.kind === 'valid' && !accepted) {
    return {
      path: example.file.path,
      message: `exemplo válido recusado: ${explain(validate.errors)}`,
    };
  }
  if (example.kind === 'invalid' && accepted) {
    return { path: example.file.path, message: 'exemplo inválido aceito' };
  }
  return undefined;
}

function parse(file: ContractFile): ParsedJson | Refusal {
  try {
    return { ok: true, value: JSON.parse(file.text) };
  } catch (error) {
    return {
      ok: false,
      problem: {
        path: file.path,
        message: `JSON inválido: ${reasonOf(error)}`,
      },
    };
  }
}

function explain(errors: ValidateFunction['errors']): string {
  const lines: string[] = [];
  for (const error of errors ?? []) {
    lines.push(describeError(error));
  }
  return lines.join('; ');
}

function describeError(error: ErrorObject): string {
  const where = error.instancePath === '' ? ROOT_POINTER : error.instancePath;
  return `${where} ${error.message}`;
}

function reasonOf(error: unknown): string {
  if (error instanceof Error) {
    return error.message;
  }
  return String(error);
}

function isJsonObject(value: unknown): value is JsonObject {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

if (import.meta.main) {
  process.exitCode = main({
    root: join(import.meta.dirname, '..'),
    log: console,
  });
}
