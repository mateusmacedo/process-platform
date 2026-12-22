import type { Ajv2020, ValidateFunction } from 'ajv/dist/2020.js';
import {
  type ContractFile,
  type ContractProblem,
  parseContractFile,
  type Refusal,
  reasonOf,
} from './contract-sources.js';
import { checkExamples, type Example } from './example-check.js';

export type JsonObject = Record<string, unknown>;

export interface SchemaCheck {
  readonly file: ContractFile;
  /** O nome da mensagem, como `card.created.v1`, tirado do nome do arquivo. */
  readonly message: string;
  readonly examples: readonly Example[];
  readonly ajv: Ajv2020;
}

interface IdentityCheck {
  readonly path: string;
  readonly message: string;
  readonly schema: JsonObject;
}

export interface CompileRequest {
  readonly ajv: Ajv2020;
  readonly path: string;
  readonly schema: JsonObject;
}

export interface CompiledSchema {
  readonly ok: true;
  readonly validate: ValidateFunction;
}

const DRAFT_2020_12 = 'https://json-schema.org/draft/2020-12/schema';
const ID_PREFIX = 'urn:process-platform:contracts:';

/** Confere o esquema (JSON, identidade e compilação no Ajv) e, com ele compilado, os exemplos da mensagem. */
export function checkSchema(check: SchemaCheck): ContractProblem[] {
  const path = check.file.path;
  const parsed = parseContractFile(check.file);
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
  return checkExamples({
    schema: check.file,
    message: check.message,
    examples: check.examples,
    validate: compiled.validate,
  });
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

/** O esquema compilado no Ajv, ou o problema com o motivo da recusa. */
export function compile(request: CompileRequest): CompiledSchema | Refusal {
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

export function isJsonObject(value: unknown): value is JsonObject {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}
