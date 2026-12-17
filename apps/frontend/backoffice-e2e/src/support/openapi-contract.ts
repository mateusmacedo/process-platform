import { readFileSync } from 'node:fs';
import Ajv2020, {
  type ErrorObject,
  type ValidateFunction,
} from 'ajv/dist/2020';
import { parse } from 'yaml';

import { contractRefsOf } from './contract-schemas';
import {
  type OperationParameter,
  type ParameterSources,
  parameterValue,
} from './openapi-parameters';

const JSON_MEDIA_TYPE = 'application/json';
const PATH_PARAMETER = /\{([^}]+)\}/g;
const PATH_SEGMENT = '([^/]+)';
const COMPONENT_SCHEMA_PREFIX = '#/components/schemas/';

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

interface MediaType {
  readonly schema?: unknown;
}

interface Content {
  readonly [mediaType: string]: MediaType;
}

/** O corpo do pedido ou da resposta de uma operação. */
interface Payload {
  readonly content?: Content;
}

interface Operation {
  readonly parameters?: readonly OperationParameter[];
  readonly requestBody?: Payload;
  readonly responses: Readonly<Record<string, Payload>>;
}

interface Contract {
  readonly paths: Readonly<Record<string, Readonly<Record<string, Operation>>>>;
}

/** Uma operação do contrato que casou com o pedido, com os parâmetros do caminho já lidos. */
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
  /**
   * O schema nomeado que vale para o corpo de um status que o contrato declara sem corpo JSON; sem ele, o corpo nessa
   * resposta é desvio.
   */
  readonly undeclaredBodySchema?: string;
}

/** O método e o caminho do pedido, sem o prefixo do BFF. */
export interface MatchParams {
  readonly method: string;
  readonly path: string;
}

export interface CheckRequestParams {
  readonly operation: MatchedOperation;
  /** Os cabeçalhos do pedido, com o nome em minúsculas, como o Playwright os entrega. */
  readonly headers: Readonly<Record<string, string>>;
  readonly query: URLSearchParams;
  readonly body: unknown;
}

export interface CheckParametersParams extends ParameterSources {
  readonly operation: MatchedOperation;
}

/** Um valor que deve seguir um schema de `components/schemas` do contrato, pelo nome. */
export interface CheckSchemaParams {
  readonly name: string;
  readonly value: unknown;
}

/** O contrato lido do OpenAPI gerado do serviço, para casar os pedidos e conferir o que o fake responde. */
export interface OpenApiContract {
  /** A operação do contrato para o método e o caminho, ou `null` fora dele. */
  readonly match: (params: MatchParams) => MatchedOperation | null;
  /** Os desvios do pedido frente ao contrato: cabeçalho, consulta ou corpo. Vazio quando confere. */
  readonly checkRequest: (params: CheckRequestParams) => readonly string[];
  /** Os desvios da resposta frente ao contrato. Vazio quando confere. */
  readonly checkResponse: (params: CheckResponseParams) => readonly string[];
  /** Os desvios dos valores dos parâmetros de cabeçalho e de consulta frente ao schema de cada um. */
  readonly checkParameters: (
    params: CheckParametersParams,
  ) => readonly string[];
  /** Os desvios do valor frente ao schema nomeado do contrato, para o que não é corpo JSON, como o `data` de um evento. */
  readonly checkSchema: (params: CheckSchemaParams) => readonly string[];
}

interface Route {
  readonly template: string;
  readonly pattern: RegExp;
  readonly names: readonly string[];
}

function routeOf(template: string): Route {
  const names: string[] = [];
  for (const parameter of template.matchAll(PATH_PARAMETER)) {
    names.push(parameter[1]);
  }
  const source = template.replace(PATH_PARAMETER, PATH_SEGMENT);
  return { template, pattern: new RegExp(`^${source}$`), names };
}

interface PathParamsRead {
  readonly route: Route;
  /** O resultado do `exec` do padrão da rota sobre o caminho. */
  readonly found: RegExpExecArray;
}

function pathParamsOf({
  route,
  found,
}: PathParamsRead): Record<string, string> {
  const params: Record<string, string> = {};
  for (const [index, name] of route.names.entries()) {
    params[name] = decodeURIComponent(found[index + 1]);
  }
  return params;
}

function describeError(error: ErrorObject): string {
  const where = error.instancePath === '' ? '(raiz)' : error.instancePath;
  return `${where}: ${error.message ?? 'inválido'} ${JSON.stringify(error.params)}`;
}

function jsonSchemaOf(content: Content | undefined): unknown {
  return content?.[JSON_MEDIA_TYPE]?.schema;
}

interface SchemaCheck {
  /** A chave do validador compilado: a operação e o lado (pedido ou status da resposta). */
  readonly key: string;
  readonly schema: unknown;
  readonly value: unknown;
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

interface ContractSource {
  readonly contract: Contract;
  /** O nome com que o contrato inteiro é registrado no Ajv, para as referências `#/components/...` resolverem. */
  readonly id: string;
}

/**
 * WHY: o contrato inteiro entra como schema para as referências `#/components/schemas/...` resolverem, e o modo
 * estrito precisa conhecer os campos da raiz do OpenAPI para não os tomar por erro de digitação. `format` só anota no
 * contrato gerado (`int32`, `date-time`, `byte`), e não é conferido.
 */
function createAjv({ contract, id }: ContractSource): Ajv2020 {
  const ajv = new Ajv2020({
    strict: true,
    allErrors: true,
    allowUnionTypes: true,
    validateFormats: false,
  });
  ajv.addVocabulary(OPENAPI_ROOT_FIELDS);
  ajv.addSchema(contract, id);
  return ajv;
}

export interface ContractFile {
  /** O caminho absoluto do `openapi.yaml` gerado do serviço. */
  readonly path: string;
  readonly id: string;
}

/**
 * WHY: o fake de um serviço no e2e só vale se fala o mesmo contrato do serviço; cada pedido e cada resposta passam pelo
 * OpenAPI gerado dele, e o desvio vira falha do teste, em vez de um fake que concorda com a tela e diverge do serviço.
 */
export function loadOpenApiContract({
  path,
  id,
}: ContractFile): OpenApiContract {
  const contract = parse(readFileSync(path, 'utf8')) as Contract;
  const ajv = createAjv({ contract, id });
  const withContractRefs = contractRefsOf(id);
  const routes = Object.keys(contract.paths).map(routeOf);
  const compiled = new Map<string, ValidateFunction>();

  function validate({ key, schema, value }: SchemaCheck): string[] {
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

  function match({ method, path }: MatchParams): MatchedOperation | null {
    const lowered = method.toLowerCase();
    for (const route of routes) {
      const found = route.pattern.exec(path);
      const declared = contract.paths[route.template][lowered];
      if (found === null || declared === undefined) {
        continue;
      }
      const params = pathParamsOf({ route, found });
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
      problems.push(...validate({ key, schema, value: request.body }));
    }
    return problems;
  }

  function checkResponse(params: CheckResponseParams): readonly string[] {
    const { operation, status, body, undeclaredBodySchema } = params;
    const response = operationOf(operation).responses[String(status)];
    if (response === undefined) {
      return [`status ${status} fora do contrato`];
    }
    const schema = jsonSchemaOf(response.content);
    if (schema === undefined) {
      if (body === undefined) {
        return [];
      }
      if (undeclaredBodySchema !== undefined) {
        return checkSchema({ name: undeclaredBodySchema, value: body });
      }
      return ['corpo numa resposta sem corpo JSON'];
    }
    const key = `${operation.method} ${operation.template} ${status}`;
    return validate({ key, schema, value: body });
  }

  function checkParameters(request: CheckParametersParams): readonly string[] {
    const { method, template } = request.operation;
    const problems: string[] = [];
    for (const parameter of operationOf(request.operation).parameters ?? []) {
      const value = parameterValue({ parameter, sources: request });
      if (value === undefined || parameter.schema === undefined) {
        continue;
      }
      const key = `${method} ${template} ${parameter.in} ${parameter.name}`;
      const found = validate({ key, schema: parameter.schema, value });
      for (const problem of found) {
        problems.push(`${parameter.name} ${problem}`);
      }
    }
    return problems;
  }

  function checkSchema({ name, value }: CheckSchemaParams): readonly string[] {
    const schema = { $ref: `${COMPONENT_SCHEMA_PREFIX}${name}` };
    return validate({ key: `schema ${name}`, schema, value });
  }

  return { match, checkRequest, checkResponse, checkParameters, checkSchema };
}
