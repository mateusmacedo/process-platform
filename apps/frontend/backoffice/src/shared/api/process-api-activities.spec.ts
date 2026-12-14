import { apiResponse, clientAnswering } from './api-test-kit';
import { createProcessApi } from './process-api';

const WORKSPACE = 'w-1';
const BASE = '/panel-api/v1/workspaces/w-1';
const SCHEMA = 'https://json-schema.org/draft/2020-12/schema';

const HTTP_REQUEST = {
  name: 'http.request',
  version: 1,
  title: 'Requisição HTTP',
  description: 'Chama um endereço da conexão HTTP do espaço.',
  category: 'request',
  connectionType: 'http',
  profile: 'standard',
  safeToRepeat: false,
  timeoutSeconds: 30,
  heartbeatSeconds: 10,
  retry: {
    initialIntervalSeconds: 1,
    backoffCoefficient: 2,
    maximumIntervalSeconds: 60,
    maximumAttempts: 5,
  },
  input: {
    $schema: SCHEMA,
    type: 'object',
    additionalProperties: false,
    properties: {
      method: {
        type: 'string',
        title: 'Método',
        enum: ['GET', 'POST'],
      },
      path: { type: 'string', title: 'Caminho' },
      due: { type: 'string', title: 'Vencimento', format: 'date' },
    },
    required: ['method', 'path'],
  },
  output: {
    $schema: SCHEMA,
    type: 'object',
    additionalProperties: false,
    properties: {
      status: { type: 'number', title: 'Situação HTTP' },
      ok: { type: 'boolean', title: 'Deu certo' },
    },
    required: ['status'],
  },
};

function apiAnswering(body: unknown) {
  const answering = clientAnswering(() => apiResponse({ body }));
  return { ...answering, api: createProcessApi(answering.client) };
}

function withInput(properties: Record<string, unknown>) {
  return {
    ...HTTP_REQUEST,
    name: 'other',
    input: { ...HTTP_REQUEST.input, properties },
  };
}

describe('createProcessApi: catálogo de atividades', () => {
  it('lê as entradas do espaço com as propriedades da entrada e da saída, na ordem do esquema', async () => {
    const { api, lastSent } = apiAnswering({ items: [HTTP_REQUEST] });

    const result = await api.listActivityTypes({ workspaceId: WORKSPACE });

    expect(lastSent().url).toBe(`${BASE}/activity-types`);
    expect(lastSent().method).toBe('GET');
    expect(result).toEqual({
      ok: true,
      value: [
        {
          name: 'http.request',
          version: 1,
          title: 'Requisição HTTP',
          description: 'Chama um endereço da conexão HTTP do espaço.',
          category: 'request',
          connectionType: 'http',
          input: [
            {
              name: 'method',
              title: 'Método',
              type: 'string',
              date: false,
              options: ['GET', 'POST'],
              required: true,
            },
            {
              name: 'path',
              title: 'Caminho',
              type: 'string',
              date: false,
              options: [],
              required: true,
            },
            {
              name: 'due',
              title: 'Vencimento',
              type: 'string',
              date: true,
              options: [],
              required: false,
            },
          ],
          output: [
            {
              name: 'status',
              title: 'Situação HTTP',
              type: 'number',
              date: false,
              options: [],
              required: true,
            },
            {
              name: 'ok',
              title: 'Deu certo',
              type: 'boolean',
              date: false,
              options: [],
              required: false,
            },
          ],
        },
      ],
    });
  });

  it.each([
    ['objeto aninhado', { data: { type: 'object', title: 'Dados' } }],
    ['lista', { tags: { type: 'array', title: 'Etiquetas' } }],
    ['propriedade sem título', { path: { type: 'string' } }],
    [
      'formato que não é data',
      { mail: { type: 'string', title: 'E-mail', format: 'email' } },
    ],
    [
      'lista de valores num número',
      { count: { type: 'number', title: 'Quantidade', enum: [1, 2] } },
    ],
  ])('descarta a entrada com %s e mantém as outras', async (_, properties) => {
    const { api } = apiAnswering({
      items: [withInput(properties), HTTP_REQUEST],
    });

    const result = await api.listActivityTypes({ workspaceId: WORKSPACE });

    expect(result.ok && result.value.map((entry) => entry.name)).toEqual([
      'http.request',
    ]);
  });

  it.each([
    ['categoria desconhecida', { category: 'webhook' }],
    ['tipo de conexão desconhecido', { connectionType: 'ftp' }],
    ['versão que não é inteiro positivo', { version: 0 }],
    ['sem título', { title: '' }],
    ['sem esquema de saída', { output: undefined }],
  ])('descarta a entrada com %s', async (_, change) => {
    const { api } = apiAnswering({ items: [{ ...HTTP_REQUEST, ...change }] });

    const result = await api.listActivityTypes({ workspaceId: WORKSPACE });

    expect(result).toEqual({ ok: true, value: [] });
  });

  it('recusa a resposta sem a lista de itens', async () => {
    const { api } = apiAnswering({ entries: [HTTP_REQUEST] });

    const result = await api.listActivityTypes({ workspaceId: WORKSPACE });

    expect(result.ok).toBe(false);
  });
});
