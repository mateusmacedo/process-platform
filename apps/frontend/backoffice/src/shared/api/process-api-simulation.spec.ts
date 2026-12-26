import { apiResponse, clientAnswering } from './api-test-kit';
import { createProcessApi } from './process-api';

const BASE = '/panel-api/v1/workspaces/w-1';
const DOCUMENT = { version: 2, graph: { nodes: [], edges: [] }, lanes: [] };

function apiAnswering(response: () => Response) {
  const answering = clientAnswering(response);
  return { ...answering, api: createProcessApi(answering.client) };
}

describe('createProcessApi: simulação', () => {
  it('só manda o Início quando a pessoa escolheu um', async () => {
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({ body: { status: 'running', applied: 0, trail: [] } }),
    );
    const run = {
      workspaceId: 'w-1',
      processId: 'p-1',
      document: DOCUMENT,
      input: {},
      answers: [],
    };
    const start = { nodeId: 's', definitionId: 'd', values: { valor: 3 } };

    await api.simulateProcess(run);
    expect(lastSent()?.body).not.toHaveProperty('start');
    await api.simulateProcess({ ...run, start });
    expect(lastSent()?.body).toMatchObject({ start });
  });

  it('envia o desenho, os dados de exemplo e as respostas e lê o resultado', async () => {
    const { api, lastSent } = apiAnswering(() =>
      apiResponse({
        body: {
          status: 'running',
          applied: 1,
          trail: [{ type: 'process-started' }],
          open: [],
          states: { start: 'done' },
          takenExits: ['start:out'],
          issues: [],
        },
      }),
    );

    const run = {
      workspaceId: 'w-1',
      processId: 'p-1',
      document: DOCUMENT,
      input: { Pedido: { 'f-valor': '1500' } },
      answers: [
        {
          type: 'complete',
          step: 'Pedido',
          token: 'token-1',
          values: { 'f-obs': 'urgente' },
          note: 'ok',
        },
      ],
    } as const;
    const outcome = await api.simulateProcess(run);

    expect(lastSent()).toMatchObject({
      url: `${BASE}/processes/p-1/simulations`,
      method: 'POST',
      body: {
        document: DOCUMENT,
        input: run.input,
        answers: run.answers,
      },
    });
    expect(outcome).toEqual({
      ok: true,
      value: {
        status: 'running',
        outcome: null,
        applied: 1,
        trail: [{ type: 'process-started' }],
        open: [],
        states: new Map([['start', 'done']]),
        takenExits: new Set(['start:out']),
        progress: new Map(),
        issues: [],
        correlations: [],
      },
    });
  });

  it('trata como resposta inesperada o corpo fora do contrato', async () => {
    const { api } = apiAnswering(() =>
      apiResponse({ body: { status: 'pausada', applied: 0 } }),
    );

    const outcome = await api.simulateProcess({
      workspaceId: 'w-1',
      processId: 'p-1',
      document: DOCUMENT,
      input: {},
      answers: [],
    });

    expect(outcome).toMatchObject({
      ok: false,
      error: { kind: 'unexpected', status: 200 },
    });
  });

  it('deixa passar a recusa do serviço com o code dela', async () => {
    const { api } = apiAnswering(() =>
      apiResponse({
        status: 400,
        body: {
          error: {
            code: 'invalid_input',
            message: 'Resposta inválida.',
            requestId: 'r-1',
          },
        },
      }),
    );

    const outcome = await api.simulateProcess({
      workspaceId: 'w-1',
      processId: 'p-1',
      document: DOCUMENT,
      input: {},
      answers: [],
    });

    expect(outcome).toMatchObject({
      ok: false,
      error: { kind: 'invalid', status: 400 },
    });
  });
});
