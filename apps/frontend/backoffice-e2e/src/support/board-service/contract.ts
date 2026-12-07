import { readFileSync } from 'node:fs';
import { join } from 'node:path';

import { workspaceRoot } from '@nx/devkit';
import Ajv2020, {
  type ErrorObject,
  type ValidateFunction,
} from 'ajv/dist/2020';
import { parse } from 'yaml';

const CONTRACT_PATH = join(
  workspaceRoot,
  'apps',
  'backend',
  'board',
  'openapi',
  'openapi.yaml',
);
const CONTRACT_ID = 'board';
const LOCAL_REF_PREFIX = '#/';
const JSON_MEDIA_TYPE = 'application/json';
const PATH_PARAMETER = /\{([^}]+)\}/g;

// NOTE: campos da raiz de um documento OpenAPI 3.1, que não são palavras de JSON Schema.
const OPENAPI_ROOT_FIELDS = [
  'openapi',
  'info',
  'jsonSchemaDialect',
  'servers',
  'paths',
  'webhooks',
  'components',
  'security',
  'tags',
  'externalDocs',
];

interface Parameter {
  readonly name: string;
  readonly in: string;
  readonly required?: boolean;
}

interface Content {
  readonly [mediaType: string]: { readonly schema?: unknown };
}

interface Operation {
  readonly parameters?: readonly Parameter[];
  readonly requestBody?: { readonly content?: Content };
  readonly responses: Readonly<Record<string, { readonly content?: Content }>>;
}

interface Contract {
  readonly paths: Readonly<Record<string, Readonly<Record<string, Operation>>>>;
}

/** Uma operação do contrato do `board` que casou com o pedido, com os parâmetros do caminho já lidos. */
export interface MatchedOperation {
  /** O caminho como está no contrato, como `/v1/workspaces/{workspaceId}/cards/{cardId}`. */
  readonly template: string;
  readonly method: string;
  readonly params: Readonly<Record<string, string>>;
}

export interface CheckResponseParams {
  readonly operation: MatchedOperation;
  readonly status: number;
  readonly body: unknown;
}

export interface CheckRequestParams {
  readonly operation: MatchedOperation;
  /** Os cabeçalhos do pedido, com o nome em minúsculas, como o Playwright os entrega. */
  readonly headers: Readonly<Record<string, string>>;
  readonly query: URLSearchParams;
  readonly body: unknown;
}

/** O contrato do `board` lido do OpenAPI gerado do serviço, para casar os pedidos e conferir o que o fake responde. */
export interface BoardContract {
  /** A operação do contrato para o método e o caminho (sem o prefixo do BFF), ou `null` fora dele. */
  readonly match: (method: string, path: string) => MatchedOperation | null;
  /** Os desvios do pedido frente ao contrato: cabeçalho, consulta ou corpo. Vazio quando confere. */
  readonly checkRequest: (params: CheckRequestParams) => readonly string[];
  /** Os desvios da resposta frente ao contrato. Vazio quando confere. */
  readonly checkResponse: (params: CheckResponseParams) => readonly string[];
}

interface Route {
  readonly template: string;
  readonly pattern: RegExp;
  readonly names: readonly string[];
}

function routeOf(template: string): Route {
  const names: string[] = [];
  const source = template.replace(PATH_PARAMETER, (_text, name: string) => {
    names.push(name);
    return '([^/]+)';
  });
  return { template, pattern: new RegExp(`^${source}$`), names };
}

function describeError(error: ErrorObject): string {
  const where = error.instancePath === '' ? '(raiz)' : error.instancePath;
  return `${where}: ${error.message ?? 'inválido'} ${JSON.stringify(error.params)}`;
}

/** A cópia do schema com as referências locais apontando para o contrato inteiro, registrado no Ajv. */
function withContractRefs(schema: unknown): unknown {
  if (Array.isArray(schema)) {
    return schema.map(withContractRefs);
  }
  if (typeof schema !== 'object' || schema === null) {
    return schema;
  }
  const copy: Record<string, unknown> = {};
  for (const [key, value] of Object.entries(schema)) {
    const isLocalRef =
      key === '$ref' &&
      typeof value === 'string' &&
      value.startsWith(LOCAL_REF_PREFIX);
    copy[key] = isLocalRef ? `${CONTRACT_ID}${value}` : withContractRefs(value);
  }
  return copy;
}

function jsonSchemaOf(content: Content | undefined): unknown {
  return content?.[JSON_MEDIA_TYPE]?.schema;
}

interface MissingParams {
  readonly operation: Operation;
  readonly request: CheckRequestParams;
}

function missingParameters({ operation, request }: MissingParams): string[] {
  const problems: string[] = [];
  for (const parameter of operation.parameters ?? []) {
    if (parameter.required !== true) {
      continue;
    }
    const headerMissing =
      parameter.in === 'header' &&
      !(parameter.name.toLowerCase() in request.headers);
    if (headerMissing) {
      problems.push(`cabeçalho obrigatório ausente: ${parameter.name}`);
    }
    if (parameter.in === 'query' && !request.query.has(parameter.name)) {
      problems.push(`parâmetro obrigatório ausente: ${parameter.name}`);
    }
  }
  return problems;
}

/**
 * WHY: o contrato inteiro entra como schema para as referências `#/components/schemas/...` resolverem, e o modo
 * estrito precisa conhecer os campos da raiz do OpenAPI para não os tomar por erro de digitação. `format` só anota no
 * contrato gerado (`int32`, `date-time`, `byte`), como no mock do painel, e não é conferido.
 */
function createAjv(contract: Contract): Ajv2020 {
  const ajv = new Ajv2020({
    strict: true,
    allErrors: true,
    allowUnionTypes: true,
    validateFormats: false,
  });
  ajv.addVocabulary(OPENAPI_ROOT_FIELDS);
  ajv.addSchema(contract, CONTRACT_ID);
  return ajv;
}

/**
 * WHY: o fake do `board` no e2e só vale se fala o mesmo contrato do serviço; cada pedido e cada resposta passam pelo
 * OpenAPI gerado dele, e o desvio vira falha do teste, em vez de um fake que concorda com a tela e diverge do serviço.
 */
export function loadBoardContract(): BoardContract {
  const contract = parse(readFileSync(CONTRACT_PATH, 'utf8')) as Contract;
  const ajv = createAjv(contract);
  const routes = Object.keys(contract.paths).map(routeOf);
  const compiled = new Map<string, ValidateFunction>();

  function validate(key: string, schema: unknown, value: unknown): string[] {
    let check = compiled.get(key);
    if (check === undefined) {
      check = ajv.compile(withContractRefs(schema) as object);
      compiled.set(key, check);
    }
    return check(value) ? [] : (check.errors ?? []).map(describeError);
  }

  function operationOf(matched: MatchedOperation): Operation {
    return contract.paths[matched.template][matched.method];
  }

  function match(method: string, path: string): MatchedOperation | null {
    const lowered = method.toLowerCase();
    for (const route of routes) {
      const found = route.pattern.exec(path);
      const declared = contract.paths[route.template][lowered];
      if (found === null || declared === undefined) {
        continue;
      }
      const params: Record<string, string> = {};
      route.names.forEach((name, index) => {
        params[name] = decodeURIComponent(found[index + 1]);
      });
      return { template: route.template, method: lowered, params };
    }
    return null;
  }

  function checkRequest(request: CheckRequestParams): readonly string[] {
    const operation = operationOf(request.operation);
    const problems = missingParameters({ operation, request });
    const schema = jsonSchemaOf(operation.requestBody?.content);
    if (schema !== undefined) {
      const key = `${request.operation.method} ${request.operation.template} request`;
      problems.push(...validate(key, schema, request.body));
    }
    return problems;
  }

  function checkResponse(params: CheckResponseParams): readonly string[] {
    const { operation, status, body } = params;
    const response = operationOf(operation).responses[String(status)];
    if (response === undefined) {
      return [`status ${status} fora do contrato`];
    }
    const schema = jsonSchemaOf(response.content);
    if (schema === undefined) {
      return body === undefined ? [] : ['corpo numa resposta sem corpo JSON'];
    }
    const key = `${operation.method} ${operation.template} ${status}`;
    return validate(key, schema, body);
  }

  return { match, checkRequest, checkResponse };
}
