import { apiResponse, clientAnswering } from './api-test-kit';
import { createAssistanceApi } from './assistance-api';
import { toSettingsBody, toSuggestion } from './assistance-contract-readers';

const AT = { workspaceId: 'w 1' };
const BASE = '/panel-api/v1/workspaces/w%201/assistance';

const REQUEST = {
  intent: 'describeProcess',
  text: 'Triar o pedido',
  answers: [],
  base: {
    processId: 'p-1',
    draftRevision: 3,
    editorChange: 2,
    levelPath: [],
  },
} as const;

const PART = {
  seq: 1,
  kind: 'understanding',
  understanding: 'Há uma triagem.',
  sourceExcerpt: '',
  replaces: 0,
  reason: '',
  explained: false,
  content: {},
};

function apiAnswering(answer: () => Response) {
  const answering = clientAnswering(answer);
  return { ...answering, api: createAssistanceApi(answering.client) };
}

describe('createAssistanceApi', () => {
  it('lê como revisão 0 a configuração nunca gravada, cujo ETag é "0"', async () => {
    const { api } = apiAnswering(
      () =>
        new Response(JSON.stringify({ enabled: false }), {
          status: 200,
          headers: { ETag: '"0"' },
        }),
    );

    const result = await api.readSettings(AT);

    expect(result).toEqual({
      ok: true,
      value: { enabled: false, revision: 0 },
    });
  });

  it('grava a configuração com If-Match e a chave, inclusive na revisão 0', async () => {
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({
        body: { enabled: true, provider: 'openai' },
        revision: 1,
      }),
    );

    const result = await api.changeSettings({
      ...AT,
      enabled: true,
      provider: 'openai',
      revision: 0,
      idempotencyKey: 'k-1',
    });

    expect(result).toEqual({
      ok: true,
      value: { enabled: true, provider: 'openai', revision: 1 },
    });
    const sent = lastSent();
    expect(sent.url).toBe(`${BASE}/settings`);
    expect(sent.method).toBe('PUT');
    expect(sent.headers['if-match']).toBe('"0"');
    expect(sent.headers['idempotency-key']).toBe('k-1');
    expect(sent.body).toEqual({ enabled: true, provider: 'openai' });
  });

  it('pede a sugestão com a chave e devolve o id do 202', async () => {
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({ status: 202, body: { id: 's-1' } }),
    );

    const result = await api.requestSuggestion({
      ...AT,
      request: REQUEST,
      idempotencyKey: 'k-2',
    });

    expect(result).toEqual({ ok: true, value: { id: 's-1' } });
    expect(lastSent().url).toBe(`${BASE}/suggestions`);
    expect(lastSent().headers['idempotency-key']).toBe('k-2');
    expect(lastSent().body).toEqual(REQUEST);
  });

  it('lê as partes depois de afterPart', async () => {
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({
        body: {
          id: 's-1',
          status: 'pending',
          partial: false,
          testAnswer: true,
          parts: [PART],
        },
      }),
    );

    const result = await api.readSuggestion({
      ...AT,
      suggestionId: 's-1',
      afterPart: 0,
    });

    expect(lastSent().url).toBe(`${BASE}/suggestions/s-1?afterPart=0`);
    expect(result).toEqual({
      ok: true,
      value: {
        id: 's-1',
        status: 'pending',
        partial: false,
        testAnswer: true,
        parts: [PART],
      },
    });
  });

  it.each([
    ['situação desconhecida', { status: 'outra', parts: [] }],
    [
      'parte sem seq',
      { status: 'pending', parts: [{ ...PART, seq: undefined }] },
    ],
    [
      'parte de tipo desconhecido',
      { status: 'pending', parts: [{ ...PART, kind: 'x' }] },
    ],
  ])('recusa como resposta inesperada a leitura com %s', async (_, body) => {
    const { api } = apiAnswering(() =>
      apiResponse({
        body: { id: 's-1', partial: false, testAnswer: false, ...body },
      }),
    );

    const result = await api.readSuggestion({
      ...AT,
      suggestionId: 's-1',
      afterPart: 0,
    });

    expect(result.ok).toBe(false);
  });

  it('lista os pedidos abertos do processo', async () => {
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({ body: { items: [{ id: 's-1' }] } }),
    );

    const result = await api.listOpenSuggestions({ ...AT, processId: 'p 1' });

    expect(result).toEqual({ ok: true, value: ['s-1'] });
    expect(lastSent().url).toBe(`${BASE}/suggestions?state=open&processId=p+1`);
  });

  it.each([
    ['cancelSuggestion', 'cancel'],
    ['stopSuggestion', 'stop'],
  ] as const)('%s envia a chave para a rota %s', async (operation, route) => {
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({ body: { id: 's-1', status: 'cancelled' } }),
    );

    const result = await api[operation]({
      ...AT,
      suggestionId: 's-1',
      idempotencyKey: 'k-3',
    });

    expect(result).toEqual({
      ok: true,
      value: { id: 's-1', status: 'cancelled' },
    });
    expect(lastSent().url).toBe(`${BASE}/suggestions/s-1/${route}`);
    expect(lastSent().method).toBe('POST');
    expect(lastSent().headers['idempotency-key']).toBe('k-3');
  });
});

describe('leitura dos campos opcionais do contrato', () => {
  const suggestion = {
    id: 's-1',
    status: 'ready',
    partial: false,
    testAnswer: false,
    parts: [],
  };

  it.each([
    ['omitidos', {}],
    ['nulos', { stage: null, stageTool: null, deadline: null, revision: null }],
    ['de etapa desconhecida', { stage: 'nova' }],
  ])('lê a sugestão com os campos de etapa %s', (_, extra) => {
    expect(toSuggestion({ ...suggestion, ...extra })).toEqual(suggestion);
  });

  it('lê a etapa, a ferramenta, a revisão e o prazo', () => {
    const progress = {
      stage: 'consulting',
      stageTool: 'read_form',
      revision: 4,
      deadline: '2026-12-30T12:00:00Z',
    };

    expect(toSuggestion({ ...suggestion, ...progress })).toEqual({
      ...suggestion,
      ...progress,
    });
  });

  it('lê o teto e o gasto do mês', () => {
    const body = {
      enabled: true,
      spendLimitMicrosUsd: 10,
      spendCommittedMicrosUsd: 0,
      spendMonth: '2026-12',
    };

    expect(toSettingsBody(body)).toEqual({
      enabled: true,
      spend: { limitMicrosUsd: 10, committedMicrosUsd: 0, month: '2026-12' },
    });
  });

  it.each([
    ['nulos', null, null, null],
    ['incompletos', 10, 1, undefined],
    ['com mês fora do formato', 10, 1, '12/2026'],
    ['negativos', -1, 1, '2026-12'],
  ])('ignora os campos de gasto %s', (_, limit, committed, month) => {
    const body = {
      enabled: false,
      spendLimitMicrosUsd: limit,
      spendCommittedMicrosUsd: committed,
      spendMonth: month,
    };

    expect(toSettingsBody(body)).toEqual({ enabled: false });
  });
});
