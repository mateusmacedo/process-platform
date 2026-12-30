import { failed, succeeded } from '@/shared/api/api-result';
import { createConnectionApi } from '@/shared/api/connection-api';
import type { HttpClient, HttpRequest } from '@/shared/api/http-client';
import { createPartnerApi } from '@/shared/api/partner-api';
import { createProcessApi } from '@/shared/api/process-api';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import type { DraftWriting } from '@/shared/api/process-params';
import { createIntentKeys } from '@/shared/hooks/use-intent-key';

import { createApiDraftStore } from './api-draft-store';

const KEY = 'chave-1';
const ON = { workspaceId: 'w1', processId: 'p1' };
const WRITTEN = { ...ON, idempotencyKey: KEY };

function recordingClient() {
  const requests: HttpRequest[] = [];
  const client: HttpClient = {
    request: async (request) => {
      requests.push(request);
      return succeeded({ status: 200, body: {}, revision: null });
    },
    download: () => Promise.reject(new Error('nenhuma gravação baixa arquivo')),
  };
  return { client, requests };
}

function draftRevision(number: number) {
  return {
    id: `r${number}`,
    number,
    author: 'pessoa-9',
    at: '2026-12-30T12:00:00Z',
  };
}

describe('chave de repetição nas gravações', () => {
  it('toda gravação de processo, conexão e parceiro leva a chave', async () => {
    const { client, requests } = recordingClient();
    const processes = createProcessApi(client);
    const connections = createConnectionApi(client);
    const partners = createPartnerApi(client);
    const removal = { workspaceId: 'w1', revision: 1, idempotencyKey: KEY };

    await processes.createProcess({ ...WRITTEN, name: 'N', document: {} });
    await processes.changeProcess({ ...WRITTEN, name: 'N', revision: 1 });
    await processes.archiveProcess({ ...WRITTEN, revision: 1 });
    await processes.restoreProcess({ ...WRITTEN, revision: 1 });
    await processes.saveDraft({ ...WRITTEN, document: {}, revisionId: 'r1' });
    await processes.deactivateVersion({ ...WRITTEN, version: 1 });
    await connections.createConnection({
      ...removal,
      name: 'N',
      type: 'http',
      destination: 'https://exemplo.test',
      capacity: 1,
      ratePerMinute: 1,
    });
    await connections.changeConnection({
      ...removal,
      connectionId: 'c1',
      name: 'N',
      destination: 'https://exemplo.test',
      capacity: 1,
      ratePerMinute: 1,
    });
    await connections.removeConnection({ ...removal, connectionId: 'c1' });
    await partners.createPartner({ ...removal, type: 'role', name: 'N' });
    await partners.changePartner({
      ...removal,
      partnerId: 'a1',
      name: 'N',
      description: '',
    });
    await partners.removePartner({ ...removal, partnerId: 'a1' });

    const writes = requests.filter((request) => request.method !== 'GET');
    const keys = writes.map((request) => request.idempotencyKey);
    expect(keys).toEqual(new Array(12).fill(KEY));
  });

  it('conjuntos de exemplo e volta do rascunho levam a chave e a revisão', async () => {
    const { client, requests } = recordingClient();
    const processes = createProcessApi(client);
    const set = { ...WRITTEN, sampleSetId: 's1', revision: 2 };

    await processes.createSampleSet({ ...WRITTEN, name: 'N', answers: [] });
    await processes.changeSampleSet({
      ...set,
      name: 'N',
      answers: [],
    });
    await processes.removeSampleSet(set);
    await processes.restoreRevision({
      ...WRITTEN,
      number: 3,
      revisionId: 'rev-4',
    });
    await processes.listRevisionPage({ ...ON, cursor: 'c' });

    const sent = requests.map(({ method, path, ifMatch, idempotencyKey }) => ({
      call: `${method} ${path.slice(path.indexOf('/processes/'))}`,
      ifMatch,
      idempotencyKey,
    }));
    expect(sent).toEqual([
      { call: 'POST /processes/p1/sample-sets', idempotencyKey: KEY },
      {
        call: 'PUT /processes/p1/sample-sets/s1',
        ifMatch: 2,
        idempotencyKey: KEY,
      },
      {
        call: 'DELETE /processes/p1/sample-sets/s1',
        ifMatch: 2,
        idempotencyKey: KEY,
      },
      {
        call: 'POST /processes/p1/draft/revisions/3/restore',
        ifMatch: 'rev-4',
        idempotencyKey: KEY,
      },
      { call: 'GET /processes/p1/draft/revisions?limit=50&cursor=c' },
    ]);
  });

  it('o mesmo conteúdo repete a chave até o sucesso', () => {
    const keys = createIntentKeys();

    const first = keys.current({ a: 1 });
    const retried = keys.current({ a: 1 });
    const other = keys.current({ a: 2 });
    keys.renew();
    const afterSuccess = keys.current({ a: 2 });

    expect(retried).toBe(first);
    expect(other).not.toBe(first);
    expect(afterSuccess).not.toBe(other);
  });

  it('a gravação do rascunho repete a chave na nova tentativa e a troca no documento novo', async () => {
    const api = fakeProcessApi();
    const sent: DraftWriting[] = [];
    let failures = 1;
    const store = createApiDraftStore({
      api: {
        ...api,
        saveDraft: async (writing) => {
          sent.push(writing);
          if (failures > 0) {
            failures -= 1;
            return failed({ kind: 'network' });
          }
          const revision = draftRevision(sent.length);
          return succeeded({
            kind: 'saved' as const,
            draft: { document: writing.document, revision },
          });
        },
      },
      ...ON,
      draft: { document: {}, revision: draftRevision(0) },
      onConflict: () => undefined,
    });

    await expect(store.save('{"a":1}')).rejects.toThrow();
    await store.save('{"a":1}');
    await store.save('{"a":2}');

    const [refused, retried, next] = sent.map((item) => item.idempotencyKey);
    expect(refused).toEqual(expect.any(String));
    expect(retried).toBe(refused);
    expect(next).not.toBe(refused);
  });
});
