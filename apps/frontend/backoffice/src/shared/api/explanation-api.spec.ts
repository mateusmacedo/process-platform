import { apiResponse, clientAnswering, sentRequest } from './api-test-kit';
import { createExplanationApi } from './explanation-api';
import { toPathExplanation } from './explanation-readers';

const AT = { workspaceId: 'w 1', cardId: 'c 9' };
const BASE = '/panel-api/v1/workspaces/w%201/assistance/explanations';

const BODY = {
  cardId: 'c 9',
  runId: 'run-1',
  processId: 'p-1',
  processVersion: 3,
  generatedAt: '2026-12-31T12:00:00Z',
  statements: [
    {
      kind: 'decision',
      step: 'alcada',
      stepName: 'Alçada',
      rule: {
        mode: 'automatic',
        exits: [
          {
            id: 'alto',
            name: 'Alto',
            condition: 'etapas.pedido.valor > 1000',
            isDefault: false,
          },
          { id: 'normal', name: 'Demais', condition: null, isDefault: true },
        ],
      },
      data: [
        {
          step: 'pedido',
          key: 'valor',
          label: 'Valor',
          value: 1000,
          lastRecord: false,
        },
      ],
      takenExits: ['normal'],
      references: [{ kind: 'event', id: 'e-7' }],
    },
  ],
  limitations: [
    { code: 'condition_not_recorded', text: 'Texto.', step: 'alcada' },
  ],
  linkedRuns: [{ kind: 'child', runId: 'run-2', step: 'sub' }],
  unreadable: [{ source: 'tasks', permission: 'tasks:read' }],
  actions: [{ kind: 'proposeAdjustment', processId: 'p-1', stepId: 'alcada' }],
};

function apiAnswering(answer: () => Response) {
  const answering = clientAnswering(answer);
  return { ...answering, api: createExplanationApi(answering.client) };
}

describe('createExplanationApi', () => {
  it('lê a explicação do cartão sem enviar corpo nem chave de repetição', async () => {
    const { api, fetchMock } = apiAnswering(() => apiResponse({ body: BODY }));

    const result = await api.explain(AT);

    expect(result.ok && result.value.statements[0]?.stepName).toBe('Alçada');
    const sent = sentRequest(
      fetchMock.mock.calls[0] as Parameters<typeof fetch>,
    );
    expect(sent.method).toBe('GET');
    expect(sent.url).toContain(`${BASE}?cardId=c+9`);
    expect(sent.url).not.toContain('runId');
    expect(sent.body).toBeUndefined();
    expect(sent.headers['idempotency-key']).toBeUndefined();
  });

  it('pede a execução informada', async () => {
    const { api, fetchMock } = apiAnswering(() => apiResponse({ body: BODY }));

    await api.explain({ ...AT, runId: 'run-2' });

    const sent = sentRequest(
      fetchMock.mock.calls[0] as Parameters<typeof fetch>,
    );
    expect(sent.url).toContain('cardId=c+9&runId=run-2');
  });

  it('devolve a recusa como valor, com o código do serviço', async () => {
    const { api } = apiAnswering(() =>
      apiResponse({
        status: 409,
        body: {
          error: { code: 'assistance_disabled', message: 'Desligada.' },
        },
      }),
    );

    const result = await api.explain(AT);

    expect(!result.ok && result.error.status).toBe(409);
    expect(!result.ok && result.error.problem?.type).toBe(
      'assistance_disabled',
    );
  });
});

describe('toPathExplanation', () => {
  it('lê a resposta inteira do contrato', () => {
    expect(toPathExplanation(BODY)).toEqual(BODY);
  });

  it('aceita o cartão sem execução, com as listas vazias', () => {
    const body = {
      cardId: 'c 9',
      generatedAt: BODY.generatedAt,
      statements: [],
      limitations: [],
      linkedRuns: [],
      unreadable: [],
      actions: [],
    };

    expect(toPathExplanation(body)).toMatchObject({ statements: [] });
  });

  it('recusa o que não é uma explicação', () => {
    expect(toPathExplanation(null)).toBeNull();
    expect(toPathExplanation({ cardId: 'c 9' })).toBeNull();
    expect(
      toPathExplanation({ ...BODY, statements: [{ kind: 'guess' }] }),
    ).toBeNull();
  });
});
