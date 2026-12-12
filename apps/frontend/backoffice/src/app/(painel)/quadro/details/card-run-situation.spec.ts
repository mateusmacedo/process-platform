import { fakeRun, fakeTimelineEntry } from '@/shared/api/run-api-fake';

import { runSituation } from './card-run-situation';

const WAITING_MILESTONE = {
  taskId: null,
  step: 'marco',
  stepName: 'Em análise',
  waiting: 'milestone' as const,
  milestone: 'Em análise',
};

describe('runSituation', () => {
  it('sem execução nem reserva, é o movimento salvo', () => {
    const situation = runSituation({ run: null, canDecide: true });

    expect(situation).toMatchObject({
      kind: 'saved',
      title: 'Movimento salvo',
    });
    expect(situation.lastChange).toBeUndefined();
  });

  it('com a reserva e sem a execução no run, é o início pendente', () => {
    const situation = runSituation({
      reserved: { runId: 'run-1', startPending: true },
      run: null,
      canDecide: true,
    });

    expect(situation.title).toBe('Início do processo pendente');
  });

  it('com a etapa esperando um marco, o processo está em andamento e diz o marco', () => {
    const situation = runSituation({
      run: fakeRun({ activations: [WAITING_MILESTONE] }),
      latest: fakeTimelineEntry({
        type: 'card.milestone-requested.v1',
        occurredAt: '2026-12-10T10:00:00.000Z',
        body: { milestone: 'Em análise' },
      }),
      canDecide: true,
    });

    expect(situation).toMatchObject({
      kind: 'running',
      cause:
        'O processo pediu ao quadro para levar o cartão ao marco "Em análise".',
      lastChange: {
        at: '2026-12-10T10:00:00.000Z',
        text: 'Marco "Em análise" pedido ao quadro',
      },
    });
  });

  it('aguardando a decisão, só diz que é sua a quem tem a permissão e responde pela etapa', () => {
    const mine = runSituation({
      run: fakeRun(),
      canDecide: true,
      respondsToStep: true,
    });
    const others = runSituation({
      run: fakeRun(),
      canDecide: true,
      respondsToStep: false,
    });
    const noPermission = runSituation({
      run: fakeRun(),
      canDecide: false,
      respondsToStep: true,
    });

    expect(mine.title).toBe('Aguardando sua decisão');
    expect(mine.nextAction).toBe(
      'Decida a etapa, ou entregue-a a um cartão filho.',
    );
    expect(others.title).toBe('Aguardando decisão');
    expect(others.nextAction).toBe(
      'A etapa é de outra pessoa ou de um papel que você não tem: quem responde por ela decide.',
    );
    expect(noPermission.title).toBe('Aguardando decisão');
    expect(noPermission.nextAction).toBe(
      'Quem pode decidir tarefas neste espaço decide a etapa.',
    );
  });

  it('sem etapa em curso, o processo segue para a próxima', () => {
    const situation = runSituation({
      run: fakeRun({ activations: [] }),
      canDecide: false,
    });

    expect(situation.cause).toBe(
      'O processo está seguindo para a próxima etapa.',
    );
  });

  it('em cancelamento, diz que o pedido está a caminho', () => {
    const situation = runSituation({
      run: fakeRun({ lifecycle: 'cancelling' }),
      canDecide: true,
    });

    expect(situation.title).toBe('Cancelamento pedido');
  });

  it('encerrada por cancelamento, diz o motivo e quando', () => {
    const situation = runSituation({
      run: fakeRun({
        lifecycle: 'closed',
        activations: [],
        closing: {
          cause: 'cancelled',
          outcome: null,
          reason: 'Duplicado',
          closedAt: '2026-12-10T11:00:00.000Z',
        },
      }),
      canDecide: true,
    });

    expect(situation).toMatchObject({
      kind: 'ended',
      cause: 'O processo foi cancelado: Duplicado',
      lastChange: { at: '2026-12-10T11:00:00.000Z' },
    });
  });

  it('encerrada sem motivo nem desfecho, diz só que terminou', () => {
    const cancelled = runSituation({
      run: fakeRun({
        lifecycle: 'closed',
        closing: {
          cause: 'cancelled',
          outcome: null,
          reason: null,
          closedAt: '',
        },
      }),
      canDecide: true,
    });
    const completed = runSituation({
      run: fakeRun({
        lifecycle: 'closed',
        closing: {
          cause: 'completed',
          outcome: null,
          reason: null,
          closedAt: '',
        },
      }),
      canDecide: true,
    });
    const unknown = runSituation({
      run: fakeRun({ lifecycle: 'closed', closing: null }),
      canDecide: true,
    });

    expect(cancelled.cause).toBe('O processo foi cancelado.');
    expect(completed.cause).toBe('O processo terminou.');
    expect(unknown.cause).toBe('O processo terminou.');
  });

  it('com falha sem motivo, diz que o processo parou', () => {
    const situation = runSituation({
      run: fakeRun({
        lifecycle: 'closed',
        closing: { cause: 'failed', outcome: null, reason: null, closedAt: '' },
      }),
      canDecide: true,
    });

    expect(situation.cause).toBe('O processo parou por uma falha.');
  });
});
