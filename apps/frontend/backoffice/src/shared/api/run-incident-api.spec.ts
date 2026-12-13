import { apiResponse, clientAnswering } from './api-test-kit';
import { createRunApi } from './run-api';
import { incidentErrorMessage, runErrorMessage } from './run-errors';

const INCIDENT_BODY = {
  incidentId: 'inc-1',
  runId: 'run-1',
  activationId: 'token-1',
  step: 'sub/aprovar',
  stepName: 'Aprovar',
  cause: 'task-expired',
  state: 'open',
  openedAt: '2026-12-12T08:00:00Z',
  allowedResolutions: ['retry', 'skip', 'confirm', 'reassign'],
  choices: [{ id: 'ok', name: 'Seguir' }],
  fields: [{ id: 'f-1', label: 'Parecer', type: 'text', required: true }],
  initialValues: { 'f-1': 'Conforme' },
  cardId: 'c-1',
  boardId: 'b-1',
  processId: 'p-1',
  processVersion: 2,
};

function refusal(status: number, code: string) {
  return apiResponse({ status, body: { error: { code, message: 'x' } } });
}

describe('createRunApi, intervenções', () => {
  it('lê uma página dos incidentes abertos do workspace, com o cursor', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [INCIDENT_BODY], nextCursor: 'abc' } }),
    );

    const result = await createRunApi(client).listIncidents({
      workspaceId: 'w-1',
      state: 'open',
      cursor: 'xyz',
    });

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: '/panel-api/v1/workspaces/w-1/incidents?cursor=xyz&state=open',
    });
    expect(result).toEqual({
      ok: true,
      value: {
        nextCursor: 'abc',
        items: [
          {
            incidentId: 'inc-1',
            runId: 'run-1',
            activationId: 'token-1',
            step: 'sub/aprovar',
            stepName: 'Aprovar',
            cause: 'task-expired',
            state: 'open',
            openedAt: '2026-12-12T08:00:00Z',
            allowedResolutions: ['retry', 'skip', 'confirm', 'reassign'],
            choices: [{ id: 'ok', name: 'Seguir' }],
            fields: [
              { id: 'f-1', label: 'Parecer', type: 'text', required: true },
            ],
            initialValues: { 'f-1': 'Conforme' },
            cardId: 'c-1',
            boardId: 'b-1',
            processId: 'p-1',
            processVersion: 2,
          },
        ],
      },
    });
  });

  it('lê o incidente sem escolhas, campos nem valores iniciais como vazio e dá à etapa sem nome o endereço dela', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        body: {
          items: [
            {
              ...INCIDENT_BODY,
              stepName: undefined,
              choices: undefined,
              fields: undefined,
              initialValues: undefined,
            },
          ],
          nextCursor: null,
        },
      }),
    );

    const result = await createRunApi(client).listIncidents({
      workspaceId: 'w-1',
    });

    expect(result).toMatchObject({
      ok: true,
      value: {
        items: [
          {
            stepName: 'sub/aprovar',
            choices: [],
            fields: [],
            initialValues: {},
          },
        ],
      },
    });
  });

  it('lê o incidente fechado com a etapa, que o serviço devolve sem resoluções', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        body: {
          items: [
            { ...INCIDENT_BODY, state: 'closed', allowedResolutions: [] },
          ],
          nextCursor: null,
        },
      }),
    );

    const result = await createRunApi(client).listIncidents({
      workspaceId: 'w-1',
    });

    expect(result).toMatchObject({
      ok: true,
      value: { items: [{ state: 'closed', allowedResolutions: [] }] },
    });
  });

  it('deixa de fora a resolução que o painel não conhece, sem recusar a página', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        body: {
          items: [
            {
              ...INCIDENT_BODY,
              allowedResolutions: ['retry', 'verify-effect', 'retry'],
            },
          ],
          nextCursor: null,
        },
      }),
    );

    const result = await createRunApi(client).listIncidents({
      workspaceId: 'w-1',
    });

    expect(result).toMatchObject({
      ok: true,
      value: { items: [{ allowedResolutions: ['retry'] }] },
    });
  });

  it.each([
    ['a causa desconhecida', { cause: 'outra' }],
    ['a situação desconhecida', { state: 'outra' }],
    ['o incidente sem identificador', { incidentId: '' }],
    ['a versão do processo inválida', { processVersion: 0 }],
    ['o campo fora do formato', { fields: [{ id: 'f-1', type: 'x' }] }],
  ])('recusa a página com %s', async (_name, change) => {
    const { client } = clientAnswering(() =>
      apiResponse({
        body: { items: [{ ...INCIDENT_BODY, ...change }], nextCursor: null },
      }),
    );

    const result = await createRunApi(client).listIncidents({
      workspaceId: 'w-1',
    });

    expect(result.ok).toBe(false);
  });

  it('resolve com a chave da intenção e o corpo da resolução, sem a observação vazia', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({
        status: 202,
        body: {
          incidentId: 'inc-1',
          kind: 'skip',
          requestedAt: '2026-12-12T09:00:00Z',
        },
      }),
    );

    const result = await createRunApi(client).resolveIncident({
      workspaceId: 'w-1',
      runId: 'run-1',
      incidentId: 'inc-1',
      idempotencyKey: 'key-1',
      kind: 'skip',
      exit: 'ok',
      note: '   ',
    });

    const sent = lastSent();
    expect(sent).toMatchObject({
      method: 'POST',
      url: '/panel-api/v1/workspaces/w-1/runs/run-1/incidents/inc-1/resolutions',
    });
    expect(sent.body).toEqual({ kind: 'skip', exit: 'ok' });
    expect(sent.headers['idempotency-key']).toBe('key-1');
    expect(result).toEqual({
      ok: true,
      value: { incidentId: 'inc-1', requestedAt: '2026-12-12T09:00:00Z' },
    });
  });

  it('manda os valores do `confirm`, o responsável do `reassign` e a observação aparada', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ status: 202, body: undefined }),
    );
    const api = createRunApi(client);

    const confirmed = await api.resolveIncident({
      workspaceId: 'w-1',
      runId: 'run-1',
      incidentId: 'inc-1',
      idempotencyKey: 'key-1',
      kind: 'confirm',
      values: { 'f-1': 'Aprovado' },
      note: ' conferido ',
    });
    const confirmedBody = lastSent().body;
    await api.resolveIncident({
      workspaceId: 'w-1',
      runId: 'run-1',
      incidentId: 'inc-1',
      idempotencyKey: 'key-2',
      kind: 'reassign',
      assignee: { kind: 'role', id: 'r-fin' },
    });

    expect(confirmedBody).toEqual({
      kind: 'confirm',
      values: { 'f-1': 'Aprovado' },
      note: 'conferido',
    });
    expect(lastSent().body).toEqual({
      kind: 'reassign',
      assignee: { kind: 'role', id: 'r-fin' },
    });
    expect(confirmed).toEqual({
      ok: true,
      value: { incidentId: '', requestedAt: '' },
    });
  });

  it('manda "qualquer membro" sem id e a pessoa ou o papel com ele', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ status: 202, body: undefined }),
    );
    const api = createRunApi(client);
    const base = {
      workspaceId: 'w-1',
      runId: 'run-1',
      incidentId: 'inc-1',
      idempotencyKey: 'key-1',
      kind: 'reassign',
    } as const;

    await api.resolveIncident({
      ...base,
      assignee: { kind: 'anyone', id: null },
    });
    const anyone = lastSent().body;
    await api.resolveIncident({
      ...base,
      assignee: { kind: 'person', id: 'p-2' },
    });

    expect(anyone).toEqual({ kind: 'reassign', assignee: { kind: 'anyone' } });
    expect(lastSent().body).toEqual({
      kind: 'reassign',
      assignee: { kind: 'person', id: 'p-2' },
    });
  });

  it('recusa o recibo que não é um objeto', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({ status: 202, body: 'aceito' }),
    );

    const result = await createRunApi(client).resolveIncident({
      workspaceId: 'w-1',
      runId: 'run-1',
      incidentId: 'inc-1',
      idempotencyKey: 'key-1',
      kind: 'retry',
    });

    expect(result.ok).toBe(false);
  });

  it.each([
    [
      409,
      'incident_resolved',
      'Esta intervenção já foi resolvida. Atualize a tela para ver a situação atual.',
    ],
    [
      422,
      'resolution_not_allowed',
      'O serviço não permite esta resolução para esta intervenção. Atualize a tela e escolha outra.',
    ],
  ])('traduz a recusa %i %s no texto da tela', async (status, code, text) => {
    const { client } = clientAnswering(() => refusal(status, code));

    const result = await createRunApi(client).resolveIncident({
      workspaceId: 'w-1',
      runId: 'run-1',
      incidentId: 'inc-1',
      idempotencyKey: 'key-1',
      kind: 'retry',
    });

    expect(!result.ok && runErrorMessage(result.error)).toBe(text);
  });

  it('diz, ao resolver na pausa, que a execução precisa ser retomada', async () => {
    const { client } = clientAnswering(() => refusal(409, 'run_paused'));

    const result = await createRunApi(client).resolveIncident({
      workspaceId: 'w-1',
      runId: 'run-1',
      incidentId: 'inc-1',
      idempotencyKey: 'key-1',
      kind: 'retry',
    });

    expect(!result.ok && incidentErrorMessage(result.error)).toBe(
      'A execução está pausada, ou a pausa foi pedida: retome a execução para resolver a intervenção.',
    );
    expect(!result.ok && runErrorMessage(result.error)).toBe(
      'A execução já está pausada.',
    );
  });

  it('mantém o texto geral dos outros erros ao resolver', async () => {
    const { client } = clientAnswering(() => refusal(409, 'run_closed'));

    const result = await createRunApi(client).resolveIncident({
      workspaceId: 'w-1',
      runId: 'run-1',
      incidentId: 'inc-1',
      idempotencyKey: 'key-1',
      kind: 'retry',
    });

    expect(!result.ok && incidentErrorMessage(result.error)).toBe(
      'A execução já foi encerrada ou está em cancelamento: nada mudou.',
    );
  });
});
