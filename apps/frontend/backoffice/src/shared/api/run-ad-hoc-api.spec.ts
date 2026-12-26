import { apiResponse, clientAnswering } from './api-test-kit';
import { createRunApi } from './run-api';
import { adHocErrorMessage } from './run-errors';

const ON_RUN = { workspaceId: 'w-1', runId: 'run/1', idempotencyKey: 'key-1' };
const ACTIVITIES =
  '/panel-api/v1/workspaces/w-1/runs/run%2F1/ad-hoc-activities';

function answering(status: number, body: unknown) {
  return clientAnswering(() => apiResponse({ status, body }));
}

describe('atividades avulsas no cliente de execuções', () => {
  it('pede a atividade com o que a pessoa preencheu e a chave da intenção', async () => {
    const { client, lastSent } = answering(202, { requestId: 'key-1' });

    const result = await createRunApi(client).openAdHoc({
      ...ON_RUN,
      name: 'Ligar',
      dueAt: '2026-12-28T21:00:00.000Z',
      candidates: [{ kind: 'group', id: 'g-1' }],
    });

    const sent = lastSent();
    expect(sent).toMatchObject({
      method: 'POST',
      url: ACTIVITIES,
      body: {
        name: 'Ligar',
        dueAt: '2026-12-28T21:00:00.000Z',
        candidates: [{ kind: 'group', id: 'g-1' }],
      },
    });
    expect(sent.headers['idempotency-key']).toBe('key-1');
    expect(result).toEqual({ ok: true, value: { requestId: 'key-1' } });
  });

  it('cancela a atividade pela ativação dela', async () => {
    const { client, lastSent } = answering(202, { requestId: 'key-1' });

    const result = await createRunApi(client).cancelAdHoc({
      ...ON_RUN,
      activationId: 'ad-hoc-1',
    });

    expect(lastSent()).toMatchObject({
      method: 'POST',
      url: `${ACTIVITIES}/ad-hoc-1/cancellations`,
    });
    expect(result.ok).toBe(true);
  });

  it('não aceita um recibo sem o pedido', async () => {
    const { client } = answering(202, {});

    const result = await createRunApi(client).cancelAdHoc({
      ...ON_RUN,
      activationId: 'ad-hoc-1',
    });

    expect(result.ok).toBe(false);
  });

  it.each([
    [400, 'invalid_input', /Confira o nome, o prazo e quem a faz/],
    [409, 'run_paused', /retome a execução/],
    [409, 'activation_not_waiting', /já foi concluída ou cancelada/],
    [409, 'run_closed', /já foi encerrada/],
  ])('traduz a recusa %s %s no texto da tela', async (status, code, text) => {
    const { client } = answering(status, { error: { code, message: 'x' } });

    const result = await createRunApi(client).openAdHoc({
      ...ON_RUN,
      name: 'Ligar',
      candidates: [],
    });

    expect(!result.ok && adHocErrorMessage(result.error)).toMatch(text);
  });
});
