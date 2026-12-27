import { apiResponse, clientAnswering } from './api-test-kit';
import { createProcessApi } from './process-api';
import { fakeProcessApi } from './process-api-fake';

const ON = { workspaceId: 'w-1', processId: 'p-1' };
const FILE = { fileName: 'estoque.yaml', content: 'openapi: 3.0.3' };

const ANSWER = {
  source: { format: 'openapi', title: 'Estoque', version: null },
  operations: [],
  declarations: null,
  notices: [],
};

function apiAnswering() {
  const answering = clientAnswering(() => apiResponse({ body: ANSWER }));
  return { ...answering, api: createProcessApi(answering.client) };
}

describe('createProcessApi: leitura de contrato', () => {
  it('manda o arquivo sem operações para listar', async () => {
    const { api, lastSent } = apiAnswering();

    const result = await api.readContract({
      ...ON,
      ...FILE,
      kind: 'contract',
    });

    expect(lastSent()).toMatchObject({
      url: '/panel-api/v1/workspaces/w-1/processes/p-1/contract-readings',
      method: 'POST',
      body: { ...FILE, kind: 'contract' },
    });
    expect(lastSent().body).not.toHaveProperty('operations');
    expect(result).toEqual({ ok: true, value: ANSWER });
  });

  it('manda as operações escolhidas', async () => {
    const { api, lastSent } = apiAnswering();

    await api.readContract({
      ...ON,
      ...FILE,
      kind: 'contract',
      operations: ['GET /a'],
    });

    expect(lastSent().body).toMatchObject({ operations: ['GET /a'] });
  });

  it('o falso responde a leitura vazia até alguém dizer outra', async () => {
    const fake = fakeProcessApi();
    const reading = { ...ON, ...FILE, kind: 'contract' as const };

    expect(await fake.readContract(reading)).toMatchObject({
      ok: true,
      value: { operations: [] },
    });
    fake.respondContract(() => ANSWER);

    expect(await fake.readContract(reading)).toEqual({
      ok: true,
      value: ANSWER,
    });
    expect(fake.calls).toContain('readContract:p-1');
  });
});
