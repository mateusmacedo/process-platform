import { Validator } from '@seriousme/openapi-schema-validator';
import { describe, expect, it } from 'vitest';

import {
  closedContract,
  createValidator,
  encodePointerToken,
  listOperations,
  resolveRef,
  schemaPointer,
} from './contract.mjs';
import { readContract } from './project-files.mjs';

const contract = readContract();
const operations = listOperations(contract);

const SUCCESS = /^2/;
const PROBLEM_TYPE = 'application/problem+json';

function resolved(item) {
  return item.$ref === undefined
    ? item
    : resolveRef({ contract, ref: item.$ref });
}

function responsesOf(operation) {
  const declared = contract.paths[operation.path][operation.method].responses;
  return Object.entries(declared).map(([status, response]) => ({
    status,
    response: resolved(response),
    pointer:
      response.$ref === undefined
        ? `/paths/${encodePointerToken(operation.path)}/${operation.method}/responses/${status}`
        : response.$ref.slice(1),
  }));
}

// NOTE: cada corpo do contrato, de requisição ou de resposta, com o ponteiro
// do schema dele e os exemplos que traz.
function describedBodies() {
  const bodies = [];
  const add = ({ where, pointer, content }) => {
    for (const [type, media] of Object.entries(content ?? {})) {
      const examples = Object.values(media.examples ?? {}).map(
        (example) => resolved(example).value,
      );
      bodies.push({
        where: `${where} (${type})`,
        type,
        pointer:
          media.schema.$ref === undefined
            ? `${pointer}/content/${encodePointerToken(type)}/schema`
            : media.schema.$ref.slice(1),
        examples,
      });
    }
  };
  for (const operation of operations) {
    const { path, method } = operation;
    const base = `/paths/${encodePointerToken(path)}/${method}`;
    add({
      where: `${method} ${path}, requisição`,
      pointer: `${base}/requestBody`,
      content: contract.paths[path][method].requestBody?.content,
    });
    for (const { status, response, pointer } of responsesOf(operation)) {
      add({
        where: `${method} ${path}, resposta ${status}`,
        pointer,
        content: response.content,
      });
    }
  }
  return bodies;
}

describe('contrato OpenAPI: documento e operações', () => {
  it('é um documento OpenAPI 3.1 válido, com as referências resolvidas', async () => {
    const validator = new Validator();

    const result = await validator.validate(structuredClone(contract));

    expect(result.errors).toBeUndefined();
    expect(result.valid).toBe(true);
    expect(validator.version).toBe('3.1');
  });

  it('prevê as operações das definições, sem remover definição', () => {
    const listed = operations.map(
      (operation) => `${operation.method} ${operation.path}`,
    );

    expect(listed).toEqual([
      'get /process-definitions',
      'post /process-definitions',
      'get /process-definitions/{id}',
      'put /process-definitions/{id}',
    ]);
  });

  it('dá um operationId único a cada operação', () => {
    const ids = operations.map((operation) => operation.operationId);

    expect(ids.every((id) => typeof id === 'string' && id !== '')).toBe(true);
    expect(new Set(ids).size).toBe(ids.length);
  });
});

describe('contrato OpenAPI: recusas e revisões', () => {
  it('descreve toda recusa com Problem Details', () => {
    for (const operation of operations) {
      for (const { status, response } of responsesOf(operation)) {
        if (SUCCESS.test(status)) {
          continue;
        }
        expect(Object.keys(response.content)).toEqual([PROBLEM_TYPE]);
        expect(response.content[PROBLEM_TYPE].schema.$ref).toBe(
          `#${schemaPointer('Problem')}`,
        );
      }
    }
  });

  it('prevê 500 e 503 em toda operação', () => {
    for (const operation of operations) {
      const statuses = responsesOf(operation).map((item) => item.status);

      expect(statuses).toEqual(expect.arrayContaining(['500', '503']));
    }
  });

  it('devolve o ETag na leitura de um documento e em toda gravação', () => {
    const withTag = operations.filter(
      (operation) =>
        ['put', 'post'].includes(operation.method) ||
        (operation.method === 'get' && operation.path.endsWith('{id}')),
    );

    expect(withTag).toHaveLength(3);
    for (const operation of withTag) {
      const success = responsesOf(operation).find((item) =>
        SUCCESS.test(item.status),
      );

      expect(resolved(success.response.headers.ETag).schema.type).toBe(
        'string',
      );
    }
  });

  it('exige o If-Match e prevê 404, 412 e 428 em toda gravação de documento', () => {
    const replacements = operations.filter(
      (operation) => operation.method === 'put',
    );

    expect(replacements).toHaveLength(1);
    for (const operation of replacements) {
      const { parameters } = contract.paths[operation.path].put;
      const ifMatch = parameters
        .map(resolved)
        .find((parameter) => parameter.name === 'If-Match');
      const statuses = responsesOf(operation).map((item) => item.status);

      expect(ifMatch).toMatchObject({ in: 'header', required: true });
      expect(statuses).toEqual(
        expect.arrayContaining(['400', '404', '412', '422', '428']),
      );
    }
  });
});

describe('exemplos do contrato', () => {
  const bodies = describedBodies();
  const validate = createValidator(contract);
  const validateClosed = createValidator(closedContract(contract));

  it('todo corpo descrito traz pelo menos um exemplo', () => {
    const missing = bodies.filter((body) => body.examples.length === 0);

    expect(missing.map((body) => body.where)).toEqual([]);
  });

  it.each(bodies)('os de $where validam contra o schema', (body) => {
    for (const value of body.examples) {
      expect(validate({ pointer: body.pointer, value })).toEqual([]);
    }
  });

  it.each(bodies)(
    'os de $where só usam campo que o contrato descreve',
    (body) => {
      for (const value of body.examples) {
        expect(validateClosed({ pointer: body.pointer, value })).toEqual([]);
      }
    },
  );
});
