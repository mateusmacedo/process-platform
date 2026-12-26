import { failed } from './api-result';
import { apiResponse, clientAnswering } from './api-test-kit';
import { createProcessApi } from './process-api';
import { fakeProcessApi } from './process-api-fake';

const WORKSPACE = 'w-1';
const SCHEMA = '{"type":"object"}';

const CONVERSION = {
  structure: {
    type: 'object',
    properties: { itens: { type: 'array', items: { type: 'string' } } },
  },
  collection: true,
  description: 'Pedido de compra',
  omissions: [
    {
      code: 'external-reference',
      path: 'itens[].imposto',
      message: 'O campo "itens[].imposto" refere outro endereço.',
    },
  ],
};

interface AnswerParams {
  readonly status?: number;
  readonly body: unknown;
}

function apiAnswering(answer: AnswerParams) {
  const answering = clientAnswering(() => apiResponse(answer));
  return { ...answering, api: createProcessApi(answering.client) };
}

describe('createProcessApi: conversão de JSON Schema', () => {
  it('manda o texto do arquivo e lê a estrutura, a coleção, a descrição e o que não coube', async () => {
    const { api, lastSent } = apiAnswering({ body: CONVERSION });

    const result = await api.convertSchema({
      workspaceId: WORKSPACE,
      schema: SCHEMA,
    });

    expect(lastSent()).toMatchObject({
      url: '/panel-api/v1/workspaces/w-1/schema-conversions',
      method: 'POST',
      body: { schema: SCHEMA },
    });
    expect(result).toEqual({ ok: true, value: CONVERSION });
  });

  it('lê a resposta sem descrição', async () => {
    const { api } = apiAnswering({
      body: { ...CONVERSION, description: null, omissions: [] },
    });

    expect(
      await api.convertSchema({ workspaceId: WORKSPACE, schema: SCHEMA }),
    ).toMatchObject({ ok: true, value: { description: null, omissions: [] } });
  });

  it.each([
    ['a estrutura', { ...CONVERSION, structure: 'x' }],
    ['a coleção', { ...CONVERSION, collection: 'sim' }],
    ['a lista do que não coube', { ...CONVERSION, omissions: undefined }],
    ['um item da lista', { ...CONVERSION, omissions: ['x'] }],
    ['o motivo de um item', { ...CONVERSION, omissions: [{ code: 'a' }] }],
    ['o corpo', 'x'],
  ])('recusa a resposta sem %s no formato do contrato', async (_part, body) => {
    const { api } = apiAnswering({ body });

    expect(
      await api.convertSchema({ workspaceId: WORKSPACE, schema: SCHEMA }),
    ).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });

  it('devolve a recusa com a mensagem que o serviço escreveu', async () => {
    const message = 'O arquivo não é um JSON válido.';
    const { api } = apiAnswering({
      status: 400,
      body: { error: { code: 'invalid_input', message } },
    });

    expect(
      await api.convertSchema({ workspaceId: WORKSPACE, schema: 'x' }),
    ).toMatchObject({
      ok: false,
      error: {
        kind: 'invalid',
        status: 400,
        problem: { type: 'invalid_input', title: message },
      },
    });
  });
});

describe('fakeProcessApi: conversão de JSON Schema', () => {
  it('responde como o teste mandar e, sem resposta, com uma estrutura vazia', async () => {
    const api = fakeProcessApi();
    const converting = { workspaceId: WORKSPACE, schema: SCHEMA };

    expect(await api.convertSchema(converting)).toMatchObject({
      ok: true,
      value: { structure: { type: 'object', properties: {} } },
    });
    api.respondConversion((text) => ({ ...CONVERSION, description: text }));
    expect(await api.convertSchema(converting)).toMatchObject({
      ok: true,
      value: { description: SCHEMA },
    });
    api.failNext('convertSchema', failed({ kind: 'network' }));
    expect(await api.convertSchema(converting)).toMatchObject({ ok: false });
    expect(api.calls).toEqual([
      'convertSchema',
      'convertSchema',
      'convertSchema',
    ]);
  });
});
