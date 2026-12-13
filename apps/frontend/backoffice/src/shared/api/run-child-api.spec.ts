import { apiResponse, clientAnswering } from './api-test-kit';
import { createRunApi } from './run-api';
import { fakeRun, fakeRunApi } from './run-api-fake';
import { fakePending } from './run-api-fake-rules';
import { fakeChildActivation, fakeChildRun } from './run-child-fake';
import { runErrorMessage } from './run-errors';

const CHILD_BODY = {
  runId: 'run-2',
  cardId: 'c-1',
  boardId: 'b-1',
  processId: 'p-2',
  processVersion: 3,
  processName: 'Cobrança',
  trigger: 'manual',
  lifecycle: 'active',
  activations: [],
  parentRunId: 'run-1',
  parentActivationId: 'token-4',
};

describe('createRunApi, execução filha', () => {
  it('lê a página das filhas da execução, com o cursor, e a mãe de cada uma', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [CHILD_BODY], nextCursor: 'abc' } }),
    );

    const result = await createRunApi(client).listChildren({
      workspaceId: 'w-1',
      runId: 'run-1',
      cursor: 'xyz',
    });

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: '/panel-api/v1/workspaces/w-1/runs/run-1/children?cursor=xyz',
    });
    expect(result).toMatchObject({
      ok: true,
      value: {
        nextCursor: 'abc',
        items: [
          {
            runId: 'run-2',
            parentRunId: 'run-1',
            parentActivationId: 'token-4',
          },
        ],
      },
    });
  });

  it('lê como sem mãe a execução que não traz os campos, ou os traz nulos', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        body: {
          items: [
            {
              ...CHILD_BODY,
              parentRunId: undefined,
              parentActivationId: undefined,
            },
            {
              ...CHILD_BODY,
              runId: 'run-3',
              parentRunId: null,
              parentActivationId: null,
            },
          ],
          nextCursor: null,
        },
      }),
    );

    const result = await createRunApi(client).listRuns({ workspaceId: 'w-1' });

    expect(result).toMatchObject({
      ok: true,
      value: {
        items: [
          { parentRunId: null, parentActivationId: null },
          { parentRunId: null, parentActivationId: null },
        ],
      },
    });
  });

  it('lê a filha que a etapa espera na ativação, e sem ela a etapa fica sem o endereço', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        body: {
          ...CHILD_BODY,
          runId: 'run-1',
          parentRunId: null,
          parentActivationId: null,
          activations: [
            {
              activationId: 'token-4',
              step: 'sub-1',
              stepName: 'Cobrança',
              waiting: 'child',
              childRunId: 'run-2',
            },
            { activationId: 'token-5', step: 'sub-2', waiting: 'child' },
          ],
        },
      }),
    );

    const result = await createRunApi(client).viewRun({
      workspaceId: 'w-1',
      runId: 'run-1',
    });

    expect(result).toMatchObject({
      ok: true,
      value: {
        activations: [
          { waiting: 'child', childRunId: 'run-2' },
          { waiting: 'child', childRunId: undefined },
        ],
      },
    });
  });

  it('recusa a página de filhas fora do contrato', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        body: { items: [{ ...CHILD_BODY, lifecycle: 'x' }], nextCursor: null },
      }),
    );

    const result = await createRunApi(client).listChildren({
      workspaceId: 'w-1',
      runId: 'run-1',
    });

    expect(result.ok).toBe(false);
  });

  it('traduz a recusa de pausar ou retomar uma filha no texto da tela', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        status: 409,
        body: { error: { code: 'run_is_child', message: 'x' } },
      }),
    );

    const result = await createRunApi(client).pauseRun({
      workspaceId: 'w-1',
      runId: 'run-2',
      idempotencyKey: 'k',
    });

    expect(!result.ok && runErrorMessage(result.error)).toBe(
      'Esta é uma execução filha: pausar e retomar valem na execução mãe, e as filhas acompanham.',
    );
  });
});

describe('fakeRunApi, execução filha', () => {
  it('lista só as filhas da execução pedida e pagina', async () => {
    const runs = fakeRunApi([
      fakeRun({ activations: [fakeChildActivation()] }),
      fakeChildRun(),
      fakeChildRun({ runId: 'run-3' }),
      fakeChildRun({ runId: 'run-4', parentRunId: 'run-9' }),
    ]);
    runs.setPageSize(1);

    const first = await runs.listChildren({
      workspaceId: 'w-1',
      runId: 'run-1',
    });
    const second = await runs.listChildren({
      workspaceId: 'w-1',
      runId: 'run-1',
      cursor: first.ok ? (first.value.nextCursor ?? undefined) : undefined,
    });

    expect(first.ok && first.value.items.map((item) => item.runId)).toEqual([
      'run-2',
    ]);
    expect(second.ok && second.value.items.map((item) => item.runId)).toEqual([
      'run-3',
    ]);
    expect(second.ok && second.value.nextCursor).toBeNull();
  });

  it.each([
    ['pause', 'pauseRun'],
    ['resume', 'resumeRun'],
  ] as const)(
    'recusa %s numa filha com run_is_child, e cancelar vale',
    async (_kind, method) => {
      const runs = fakeRunApi([fakeChildRun({ lifecycle: 'paused' })]);
      const request = {
        workspaceId: 'w-1',
        runId: 'run-2',
        idempotencyKey: 'k',
      };

      const refused = await runs[method](request);
      const cancelled = await runs.cancelRun(request);

      expect(!refused.ok && refused.error.problem?.type).toBe('run_is_child');
      expect(cancelled.ok && cancelled.value.lifecycle).toBe('cancelling');
    },
  );

  it('numa execução encerrada, o encerramento vale mais que a recusa da filha', async () => {
    const runs = fakeRunApi([
      fakeChildRun({ lifecycle: 'closed', pending: fakePending('cancel') }),
    ]);

    const result = await runs.pauseRun({
      workspaceId: 'w-1',
      runId: 'run-2',
      idempotencyKey: 'k',
    });

    expect(!result.ok && result.error.problem?.type).toBe('run_closed');
  });
});
