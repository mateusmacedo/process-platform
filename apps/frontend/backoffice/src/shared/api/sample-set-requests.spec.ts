import { apiResponse, clientAnswering } from './api-test-kit';
import { createSampleSetRequests } from './sample-set-requests';

const ON = { workspaceId: 'w-1', processId: 'p-1' };
const BASE = '/panel-api/v1/workspaces/w-1/processes/p-1/sample-sets';
const SUMMARY = {
  sampleSetId: 's-1',
  name: 'Caso',
  author: 'p-ana',
  updatedAt: '2026-12-30T12:00:00Z',
  expiresAt: '2027-03-30T12:00:00Z',
  revision: 1,
};

function requestsAnswering(body: unknown) {
  const answering = clientAnswering(() => apiResponse({ body }));
  return { ...answering, requests: createSampleSetRequests(answering.client) };
}

describe('createSampleSetRequests', () => {
  it('manda o início e a entrada só quando o conjunto os tem', async () => {
    const { requests, lastSent } = requestsAnswering(SUMMARY);
    const creation = { ...ON, idempotencyKey: 'k-1', name: 'Caso' };

    await requests.createSampleSet({ ...creation, answers: [] });
    const without = lastSent();
    await requests.createSampleSet({
      ...creation,
      start: { kind: 'manual' } as never,
      input: { total: 1 } as never,
      answers: [],
    });

    expect(without.url).toBe(BASE);
    expect(without.body).toEqual({
      name: 'Caso',
      answers: [],
    });
    expect(lastSent().body).toEqual({
      name: 'Caso',
      start: { kind: 'manual' },
      input: { total: 1 },
      answers: [],
    });
  });

  it('recusa como resposta malformada o resumo sem um campo do contrato', async () => {
    const { requests } = requestsAnswering({ ...SUMMARY, author: undefined });

    const read = await requests.readSampleSet({ ...ON, sampleSetId: 's-1' });

    expect(read.ok).toBe(false);
  });
});
