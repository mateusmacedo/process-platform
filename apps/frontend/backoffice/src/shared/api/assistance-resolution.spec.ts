import { failed, kindOfStatus } from './api-result';
import { apiResponse, clientAnswering } from './api-test-kit';
import { createAssistanceApi } from './assistance-api';
import { createFakeAssistanceApi } from './assistance-api-fake';
import { RESOLUTION_CONFLICT_CODE } from './assistance-contract';
import { assistanceErrorMessage } from './assistance-errors';
import { apiRouteOf } from './client-event-routes';

const ON = { workspaceId: 'w 1', suggestionId: 's-1' };
const PATH =
  '/panel-api/v1/workspaces/w%201/assistance/suggestions/s-1/resolution';

function apiAnswering(answer: () => Response) {
  const answering = clientAnswering(answer);
  return { ...answering, api: createAssistanceApi(answering.client) };
}

async function suggestionOfFake() {
  const api = createFakeAssistanceApi();
  api.enable('w-1');
  await api.requestSuggestion({
    workspaceId: 'w-1',
    idempotencyKey: 'k-1',
    request: {
      intent: 'describeProcess',
      text: 'Triar o pedido',
      answers: [],
      base: {
        processId: 'p-1',
        draftRevision: 1,
        editorChange: 0,
        levelPath: [],
      },
    },
  });
  return api;
}

const ON_FAKE = { workspaceId: 'w-1', suggestionId: 's-1' };

describe('desfecho da sugestão', () => {
  it('registra o desfecho com a chave e aceita o 204', async () => {
    const { api, lastSent } = apiAnswering(() => apiResponse({ status: 204 }));

    const result = await api.resolveSuggestion({
      ...ON,
      body: { resolution: 'applied', validation: { errors: 0, warnings: 2 } },
      idempotencyKey: 'k-9',
    });

    expect(result.ok).toBe(true);
    const sent = lastSent();
    expect(sent.url).toBe(PATH);
    expect(sent.method).toBe('POST');
    expect(sent.headers['idempotency-key']).toBe('k-9');
    expect(sent.body).toEqual({
      resolution: 'applied',
      validation: { errors: 0, warnings: 2 },
    });
  });

  it('o falso aceita a repetição igual e recusa outro desfecho', async () => {
    const api = await suggestionOfFake();
    const discarded = {
      ...ON_FAKE,
      body: { resolution: 'discarded' },
      idempotencyKey: 'k-2',
    } as const;

    expect((await api.resolveSuggestion(discarded)).ok).toBe(true);
    expect((await api.resolveSuggestion(discarded)).ok).toBe(true);
    const other = await api.resolveSuggestion({
      ...ON_FAKE,
      body: { resolution: 'obsolete' },
      idempotencyKey: 'k-3',
    });

    expect(other).toMatchObject({
      ok: false,
      error: { status: 409, problem: { type: RESOLUTION_CONFLICT_CODE } },
    });
  });

  it('diz na tela que a sugestão já tem desfecho', () => {
    const messageOf = (type: string) => {
      const refusal = failed({
        kind: kindOfStatus(409),
        status: 409,
        problem: { type, title: type, status: 409 },
      });
      return refusal.ok ? '' : assistanceErrorMessage(refusal.error);
    };
    expect(messageOf('codigo_desconhecido')).toEqual(expect.any(String));

    expect(messageOf(RESOLUTION_CONFLICT_CODE)).not.toBe(
      messageOf('codigo_desconhecido'),
    );
  });

  it('escreve a rota do desfecho no relato de erro, sem o identificador', () => {
    expect(apiRouteOf(PATH)).toBe(
      '/panel-api/v1/workspaces/{id}/assistance/suggestions/{id}/resolution',
    );
  });
});
