import { fakeRun, fakeTimelineEntry } from '@/shared/api/run-api-fake';

import { runSituation } from './card-run-situation';

const WAITING_MILESTONE = {
  taskId: null,
  step: 'marco',
  stepName: 'Em análise',
  waiting: 'milestone' as const,
  milestone: 'Em análise',
};

const PERSON_STEP = {
  taskId: 'run-1.a-1',
  step: 'step-1',
  stepName: 'Revisar contrato',
  waiting: 'person' as const,
  milestone: null,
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

  it('com vários itens abertos na mesma etapa, diz a etapa uma vez só', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [
          { ...PERSON_STEP, taskId: 'run-1.token-2' },
          { ...PERSON_STEP, taskId: 'run-1.token-3' },
        ],
      }),
      canDecide: true,
    });

    expect(situation.cause).toBe(
      'A etapa "Revisar contrato" espera uma pessoa decidir.',
    );
  });

  it('com duas etapas esperando, diz as duas no plural', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [
          PERSON_STEP,
          {
            ...PERSON_STEP,
            taskId: 'run-1.token-4',
            stepName: 'Aprovar compra',
          },
        ],
      }),
      canDecide: true,
    });

    expect(situation.cause).toBe(
      'As etapas "Revisar contrato" e "Aprovar compra" esperam uma pessoa decidir.',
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

describe('runSituation: espera por vaga', () => {
  const WAIT = {
    columnId: 'review',
    milestone: 'Em análise',
    runId: 'run-1',
    since: '2026-12-12T10:00:00.000Z',
    deadline: '2026-12-13T10:00:00.000Z',
    state: 'waiting' as const,
  };
  const FULL_LANE = {
    id: 'review',
    title: 'Revisão',
    cards: [],
    cardCount: 3,
    wipLimit: 3,
    wipStrict: true,
  };
  const milestoneRun = fakeRun({ activations: [WAITING_MILESTONE] });

  it('diz a coluna cheia com a ocupação e o limite, desde quando e o prazo', () => {
    const situation = runSituation({
      run: milestoneRun,
      canDecide: true,
      capacityWait: WAIT,
      lanes: [FULL_LANE],
    });

    expect(situation).toMatchObject({
      kind: 'capacity-waiting',
      title: 'Aguardando vaga na coluna',
      cause:
        'O processo pediu ao quadro para levar o cartão ao marco "Em análise", e a coluna "Revisão" (3 de 3 cartões) está cheia.',
      capacityWait: { since: WAIT.since, deadline: WAIT.deadline },
    });
  });

  it('vem antes da etapa que espera uma pessoa, e depois da pausa', () => {
    const withPerson = runSituation({
      run: fakeRun(),
      canDecide: true,
      capacityWait: WAIT,
      lanes: [FULL_LANE],
    });
    const paused = runSituation({
      run: fakeRun({ lifecycle: 'paused' }),
      canDecide: true,
      capacityWait: WAIT,
    });

    expect(withPerson.kind).toBe('capacity-waiting');
    expect(paused.kind).toBe('paused');
  });

  it('sem a coluna na tela, fala da coluna do marco; com limite de um, no singular', () => {
    const missing = runSituation({
      run: milestoneRun,
      canDecide: true,
      capacityWait: WAIT,
      lanes: [],
    });
    const single = runSituation({
      run: milestoneRun,
      canDecide: true,
      capacityWait: WAIT,
      lanes: [{ ...FULL_LANE, cardCount: 1, wipLimit: 1 }],
    });
    const unlimited = runSituation({
      run: milestoneRun,
      canDecide: true,
      capacityWait: WAIT,
      lanes: [{ ...FULL_LANE, wipLimit: undefined }],
    });

    expect(missing.cause).toContain('e a coluna do marco está cheia.');
    expect(single.cause).toContain('a coluna "Revisão" (1 de 1 cartão)');
    expect(unlimited.cause).toContain('e a coluna "Revisão" está cheia.');
  });

  it('vencida, diz a falha e manda tentar de novo só a quem pode alterar o quadro', () => {
    const expired = { ...WAIT, state: 'expired' as const };
    const canRetry = runSituation({
      run: milestoneRun,
      canDecide: true,
      capacityWait: expired,
      lanes: [FULL_LANE],
      canRetryWait: true,
    });
    const cannot = runSituation({
      run: milestoneRun,
      canDecide: true,
      capacityWait: expired,
      lanes: [FULL_LANE],
    });

    expect(canRetry).toMatchObject({
      kind: 'capacity-expired',
      title: 'Vaga não abriu no prazo',
      cause:
        'O prazo venceu e a coluna "Revisão" (3 de 3 cartões) continuou cheia: o cartão não chegou ao marco "Em análise", e o processo segue parado nele.',
    });
    expect(canRetry.nextAction).toContain('"Tentar de novo"');
    expect(cannot.nextAction).toContain('Quem pode alterar o quadro');
  });

  it('ignora a espera de outra execução', () => {
    const situation = runSituation({
      run: milestoneRun,
      canDecide: true,
      capacityWait: { ...WAIT, runId: 'run-velha' },
    });

    expect(situation.kind).toBe('running');
  });
});
