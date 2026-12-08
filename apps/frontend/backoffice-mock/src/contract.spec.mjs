import { describe, expect, it } from 'vitest';

import {
  closedContract,
  createValidator,
  documentEnvelope,
  resolveRef,
  schemaPointer,
} from './contract.mjs';
import { readContract } from './project-files.mjs';

const contract = readContract();

describe('resolveRef', () => {
  it('segue a referência local, com `/` escapado no caminho', () => {
    const target = resolveRef({
      contract,
      ref: '#/paths/~1process-definitions/get',
    });
    expect(target.operationId).toBe('listProcessDefinitions');
  });

  it('recusa a referência para fora do contrato', () => {
    expect(() =>
      resolveRef({ contract, ref: 'outro.yaml#/components/schemas/Problem' }),
    ).toThrow('Referência fora do contrato');
  });

  it('recusa a referência sem destino', () => {
    expect(() =>
      resolveRef({ contract, ref: '#/components/schemas/Missing/properties' }),
    ).toThrow('Referência sem destino no contrato');
  });
});

describe('documentEnvelope', () => {
  it('leva o nível de cima do documento, sem entrar nos schemas referenciados', () => {
    const envelope = documentEnvelope({
      contract,
      schemaName: 'ProcessDefinitionDocument',
    });

    expect(envelope).toEqual({
      type: 'object',
      required: ['id', 'revision', 'schemaVersion', 'definition'],
      properties: {
        id: { type: 'string', minLength: 1 },
        revision: { type: 'integer', minimum: 1 },
        schemaVersion: { type: 'integer', minimum: 1 },
        definition: { type: 'object' },
      },
    });
  });
});

describe('closedContract', () => {
  const closed = closedContract(contract).components.schemas;

  it('fecha o schema que descreve campos, em qualquer profundidade', () => {
    const nested = closedContract({
      components: {
        schemas: {
          Outer: {
            type: 'object',
            properties: {
              list: {
                type: 'array',
                items: { type: 'object', properties: { id: {} } },
              },
            },
          },
        },
      },
    }).components.schemas.Outer;

    expect(nested.additionalProperties).toBe(false);
    expect(nested.properties.list.items.additionalProperties).toBe(false);
  });

  it('mantém aberto o schema que declara `additionalProperties`', () => {
    expect(closed.ProcessDefinitionDocument.additionalProperties).toBe(false);
    expect(closed.Problem.additionalProperties).toBe(true);
  });

  it('não altera o contrato original', () => {
    expect(
      contract.components.schemas.ProcessDefinitionDocument,
    ).not.toHaveProperty('additionalProperties');
  });
});

describe('createValidator', () => {
  const validate = createValidator(contract);
  const pointer = schemaPointer('Problem');

  it('aceita o valor que segue o schema', () => {
    const value = { type: 'about:blank', title: 'Falha', status: 500 };

    expect(validate({ pointer, value })).toEqual([]);
  });

  it('aponta o campo que falta e o campo de tipo errado', () => {
    const errors = validate({ pointer, value: { type: 'x', status: 'y' } });

    expect(errors).toHaveLength(2);
    expect(errors[0]).toContain('(raiz)');
    expect(errors[0]).toContain('"missingProperty":"title"');
    expect(errors[1]).toContain('/status');
  });

  it('não confere o formato, que o painel lê de forma mais ampla', () => {
    const definition = {
      id: 'process-1',
      name: 'Compras',
      createdAt: '26/11/2026',
      updatedAt: '26/11/2026',
      draftText: null,
      versions: [],
    };
    expect(
      validate({
        pointer: schemaPointer('ProcessDefinition'),
        value: definition,
      }),
    ).toEqual([]);
  });

  it('recusa o ponteiro que não leva a um schema', () => {
    expect(() =>
      validate({ pointer: schemaPointer('Missing'), value: {} }),
    ).toThrow('Schema ausente no contrato');
  });
});
