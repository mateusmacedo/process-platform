import { fakeActivityActivation } from '@/shared/api/run-activity-fake';
import {
  FAKE_TIMER_DUE_AT,
  fakeIncidentActivation,
  fakeMessageActivation,
  fakeMessageSubscription,
  fakeRun,
  fakeSignalActivation,
  fakeTimelineEntry,
  fakeTimerActivation,
} from '@/shared/api/run-api-fake';
import { fakePending } from '@/shared/api/run-api-fake-rules';
import { fakeChildActivation } from '@/shared/api/run-child-fake';
import { fakeCompensationActivation } from '@/shared/api/run-compensation-fake';
import type { RunData } from '@/shared/api/run-contract';
import { fakeIncident } from '@/shared/api/run-incident-fake';

import { runSituation } from './card-run-situation';

const WAITING_MILESTONE = {
  activationId: 'milestone-1',
  taskId: null,
  step: 'marco',
  stepName: 'Em análise',
  waiting: 'milestone' as const,
  milestone: 'Em análise',
};

const PERSON_STEP = {
  activationId: 'token-1',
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
      'A etapa é de outra pessoa, ou de um papel, grupo, cargo ou unidade de que você não faz parte: quem responde por ela decide.',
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

  it('encerrada por migração, diz que o processo foi migrado para outra execução', () => {
    const situation = runSituation({
      run: fakeRun({
        lifecycle: 'closed',
        closing: {
          cause: 'migrated',
          outcome: null,
          reason: null,
          closedAt: '2026-12-19T10:00:00.000Z',
        },
      }),
      canDecide: false,
    });

    expect(situation.kind).toBe('ended');
    expect(situation.cause).toBe('O processo foi migrado para outra execução.');
  });

  it('em execução migrada de outra, diz a origem antes da situação atual', () => {
    const situation = runSituation({
      run: fakeRun({ lifecycle: 'active', migratedFrom: 'run-0' }),
      canDecide: false,
    });

    expect(situation.cause.startsWith('Migrada de outra execução.')).toBe(true);
  });

  it('em execução migrada, diz a versão da origem quando a leitura dela chegou', () => {
    const situation = runSituation({
      run: fakeRun({ lifecycle: 'active', migratedFrom: 'run-0' }),
      canDecide: false,
      linkedVersions: { from: 2, to: null },
    });

    expect(situation.cause.startsWith('Migrada da versão 2.')).toBe(true);
  });

  it('encerrada por migração, diz a versão de destino quando a leitura dela chegou', () => {
    const situation = runSituation({
      run: fakeRun({
        lifecycle: 'closed',
        closing: {
          cause: 'migrated',
          outcome: null,
          reason: null,
          closedAt: '2026-12-19T10:00:00.000Z',
        },
      }),
      canDecide: false,
      linkedVersions: { from: null, to: 3 },
    });

    expect(situation.cause).toBe('O processo foi migrado para a versão 3.');
  });

  it('em execução que não veio de migração, não diz origem', () => {
    const situation = runSituation({
      run: fakeRun({ lifecycle: 'active', migratedFrom: null }),
      canDecide: false,
    });

    expect(situation.cause).not.toContain('Migrada');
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

  it('encerrada por um Fim com término, diz isso e o desfecho', () => {
    const endedWith = (label: string) =>
      runSituation({
        run: fakeRun({
          lifecycle: 'closed',
          closing: {
            cause: 'completed',
            outcome: { kind: 'other', label },
            reason: null,
            closedAt: '2026-12-10T11:00:00.000Z',
            termination: { step: 'fim', name: 'Pedido recusado' },
          },
        }),
        canDecide: true,
      });

    expect(endedWith('Recusado').cause).toBe(
      'Um Fim com término encerrou o processo: Recusado.',
    );
    expect(endedWith('').cause).toBe('Um Fim com término encerrou o processo.');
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

describe('runSituation: etapa que espera o temporizador', () => {
  it('diz que a etapa espera o temporizador e quando ele vence', () => {
    const situation = runSituation({
      run: fakeRun({ activations: [fakeTimerActivation()] }),
      latest: fakeTimelineEntry({
        type: 'run.step-activated.v1',
        occurredAt: '2026-12-10T10:00:00.000Z',
      }),
      canDecide: true,
    });

    expect(situation).toMatchObject({
      kind: 'waiting-timer',
      title: 'Aguardando o temporizador',
      cause: 'A etapa "Esperar a resposta" espera o temporizador.',
      timerDueAt: FAKE_TIMER_DUE_AT,
    });
    expect(situation.lastChange?.at).toBe('2026-12-10T10:00:00.000Z');
    expect(situation.nextAction).toContain('segue sozinha');
  });

  it('com vários temporizadores, diz o vencimento mais próximo e as etapas no plural', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [
          fakeTimerActivation({
            step: 'tarde',
            stepName: 'Cobrar',
            dueAt: '2026-12-20T09:00:00.000Z',
          }),
          fakeTimerActivation({
            step: 'cedo',
            stepName: 'Lembrar',
            dueAt: '2026-12-12T09:00:00.000Z',
          }),
        ],
      }),
      canDecide: true,
    });

    expect(situation.timerDueAt).toBe('2026-12-12T09:00:00.000Z');
    expect(situation.cause).toBe(
      'As etapas "Cobrar" e "Lembrar" esperam o temporizador.',
    );
  });

  it('sem vencimento informado, não diz quando vence', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [fakeTimerActivation({ dueAt: undefined })],
      }),
      canDecide: true,
    });

    expect(situation.kind).toBe('waiting-timer');
    expect(situation.timerDueAt).toBeUndefined();
  });

  it('a etapa que espera uma pessoa vale mais que o temporizador', () => {
    const situation = runSituation({
      run: fakeRun({ activations: [fakeTimerActivation(), PERSON_STEP] }),
      canDecide: true,
    });

    expect(situation.kind).toBe('waiting-decision');
    expect(situation.timerDueAt).toBeUndefined();
  });

  it('pausada, a situação é a pausa, e não o temporizador', () => {
    const situation = runSituation({
      run: fakeRun({
        lifecycle: 'paused',
        activations: [fakeTimerActivation()],
      }),
      canDecide: true,
    });

    expect(situation.kind).toBe('paused');
  });
});

describe('runSituation: etapa que espera uma execução filha', () => {
  it('diz que aguarda a execução filha e leva até ela', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [fakeChildActivation({ stepName: 'Conferir' })],
      }),
      canDecide: true,
    });

    expect(situation).toMatchObject({
      kind: 'waiting-child',
      title: 'Aguardando a execução filha',
      cause: 'A etapa "Conferir" espera a execução filha terminar.',
      childLinks: [{ runId: 'run-2', stepName: 'Conferir' }],
    });
  });

  it('com duas etapas esperando filha, diz as duas no plural e leva a cada filha', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [
          fakeChildActivation({ stepName: 'Conferir', childRunId: 'run-2' }),
          fakeChildActivation({
            activationId: 'token-5',
            stepName: 'Revisar',
            childRunId: 'run-3',
          }),
        ],
      }),
      canDecide: true,
    });

    expect(situation.cause).toBe(
      'As etapas "Conferir" e "Revisar" esperam as execuções filhas terminarem.',
    );
    expect(situation.childLinks).toEqual([
      { runId: 'run-2', stepName: 'Conferir' },
      { runId: 'run-3', stepName: 'Revisar' },
    ]);
  });

  it('deixa sem link a etapa que o serviço não ligou a uma filha', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [fakeChildActivation({ childRunId: undefined })],
      }),
      canDecide: true,
    });

    expect(situation.kind).toBe('waiting-child');
    expect(situation.childLinks).toEqual([]);
  });

  it('vale mais que o marco pedido ao quadro, que se resolve em instantes', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [fakeChildActivation(), WAITING_MILESTONE],
      }),
      canDecide: true,
    });

    expect(situation.kind).toBe('waiting-child');
  });

  it('vale menos que a etapa que espera uma pessoa, um sinal ou um temporizador', () => {
    const kind = (...others: RunData['activations']) =>
      runSituation({
        run: fakeRun({ activations: [fakeChildActivation(), ...others] }),
        canDecide: true,
      }).kind;

    expect(kind(fakeTimerActivation())).toBe('waiting-timer');
    expect(kind(fakeSignalActivation())).toBe('waiting-signal');
    expect(
      kind({
        ...WAITING_MILESTONE,
        taskId: 'run-1.a-2',
        waiting: 'person',
      }),
    ).toBe('waiting-decision');
  });

  it('vale menos que o incidente e que a pausa pedida', () => {
    const run = (overrides: Partial<RunData>) =>
      runSituation({
        run: fakeRun({ activations: [fakeChildActivation()], ...overrides }),
        canDecide: true,
      }).kind;

    expect(
      run({
        activations: [fakeChildActivation(), fakeIncidentActivation()],
      }),
    ).toBe('incident');
    expect(run({ pending: fakePending('pause') })).toBe('pause-requested');
  });
});

describe('runSituation: etapa que espera uma mensagem', () => {
  const DUE_AT = '2026-12-12T09:00:00.000Z';
  const OTHER_STEP = {
    activationId: 'token-5',
    step: 'message-2',
    stepName: 'Receber a nota',
  };

  it('diz a mensagem e o prazo mais próximo', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [fakeMessageActivation({ dueAt: DUE_AT })],
        messageSubscriptions: [
          fakeMessageSubscription(),
          fakeMessageSubscription({
            messageName: 'aviso',
            exception: { id: 'x', name: 'Aviso', interrupting: false },
          }),
        ],
      }),
      canDecide: true,
      canSignal: true,
    });

    expect(situation).toMatchObject({
      kind: 'waiting-message',
      cause: 'A etapa "Receber o pedido" espera a mensagem "pedido.recebido".',
      messageDueAt: DUE_AT,
    });
  });

  it('não escolhe um nome quando as etapas esperam mensagens diferentes', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [
          fakeMessageActivation(),
          fakeMessageActivation(OTHER_STEP),
        ],
        messageSubscriptions: [
          fakeMessageSubscription(),
          fakeMessageSubscription({ ...OTHER_STEP, messageName: 'nota' }),
        ],
      }),
      canDecide: true,
    });

    expect(situation.cause).toBe(
      'As etapas "Receber o pedido" e "Receber a nota" esperam uma mensagem.',
    );
    expect(situation.messageDueAt).toBeUndefined();
  });

  it('o sinal vale mais que a mensagem, e a mensagem mais que o temporizador', () => {
    const kindOf = (activations: RunData['activations']) =>
      runSituation({ run: fakeRun({ activations }), canDecide: true }).kind;

    expect(kindOf([fakeMessageActivation(), fakeSignalActivation()])).toBe(
      'waiting-signal',
    );
    expect(kindOf([fakeTimerActivation(), fakeMessageActivation()])).toBe(
      'waiting-message',
    );
  });
});

describe('runSituation: etapa que espera um sinal', () => {
  const DUE_AT = '2026-12-12T09:00:00.000Z';

  it('diz o evento esperado e o prazo, e manda registrar o sinal a quem tem a permissão', () => {
    const situation = runSituation({
      run: fakeRun({ activations: [fakeSignalActivation({ dueAt: DUE_AT })] }),
      canDecide: true,
      canSignal: true,
    });

    expect(situation).toMatchObject({
      kind: 'waiting-signal',
      title: 'Aguardando um sinal',
      cause:
        'A etapa "Aguardar o pagamento" espera o evento "pagamento-confirmado".',
      nextAction: 'Registre o sinal na etapa quando o evento acontecer.',
      signalDueAt: DUE_AT,
    });
  });

  it('sem a permissão, diz que quem gere execuções registra o sinal', () => {
    const situation = runSituation({
      run: fakeRun({ activations: [fakeSignalActivation()] }),
      canDecide: true,
      canSignal: false,
    });

    expect(situation.nextAction).toBe(
      'Quem pode gerir execuções neste espaço registra o sinal da etapa.',
    );
  });

  it('sem prazo no nó, não diz o prazo', () => {
    const situation = runSituation({
      run: fakeRun({ activations: [fakeSignalActivation()] }),
      canDecide: true,
    });

    expect(situation.signalDueAt).toBeUndefined();
  });

  it('com vários prazos, diz o mais próximo', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [
          fakeSignalActivation({
            activationId: 'token-3',
            dueAt: '2026-12-20T09:00:00.000Z',
          }),
          fakeSignalActivation({
            activationId: 'token-4',
            step: 'signal-2',
            dueAt: DUE_AT,
          }),
        ],
      }),
      canDecide: true,
    });

    expect(situation.signalDueAt).toBe(DUE_AT);
  });

  it('sem evento no nó, diz só que a etapa espera um sinal', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [fakeSignalActivation({ eventName: undefined })],
      }),
      canDecide: true,
    });

    expect(situation.cause).toBe(
      'A etapa "Aguardar o pagamento" espera um sinal.',
    );
  });

  it('com duas etapas do mesmo evento, diz o evento uma vez', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [
          fakeSignalActivation(),
          fakeSignalActivation({
            activationId: 'token-4',
            step: 'signal-2',
            stepName: 'Cobrar',
          }),
        ],
      }),
      canDecide: true,
    });

    expect(situation.cause).toBe(
      'As etapas "Aguardar o pagamento" e "Cobrar" esperam o evento "pagamento-confirmado".',
    );
  });

  it('com eventos diferentes, não nomeia o evento', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [
          fakeSignalActivation(),
          fakeSignalActivation({
            activationId: 'token-4',
            step: 'signal-2',
            stepName: 'Cobrar',
            eventName: 'cobranca-paga',
          }),
        ],
      }),
      canDecide: true,
    });

    expect(situation.cause).toBe(
      'As etapas "Aguardar o pagamento" e "Cobrar" esperam um sinal.',
    );
  });

  it('a etapa que espera uma pessoa vale mais que o sinal, e o sinal vale mais que o temporizador', () => {
    const withPerson = runSituation({
      run: fakeRun({ activations: [fakeSignalActivation(), PERSON_STEP] }),
      canDecide: true,
    });
    const withTimer = runSituation({
      run: fakeRun({
        activations: [fakeTimerActivation(), fakeSignalActivation()],
      }),
      canDecide: true,
    });

    expect(withPerson.kind).toBe('waiting-decision');
    expect(withTimer.kind).toBe('waiting-signal');
    expect(withTimer.timerDueAt).toBeUndefined();
  });

  it('pausada, a situação é a pausa', () => {
    const situation = runSituation({
      run: fakeRun({
        lifecycle: 'paused',
        activations: [fakeSignalActivation()],
      }),
      canDecide: true,
    });

    expect(situation.kind).toBe('paused');
  });
});

describe('runSituation: pausa e retomada solicitadas', () => {
  const MILESTONE_WAIT = {
    columnId: 'review',
    milestone: 'Em análise',
    runId: 'run-1',
    since: '2026-12-12T10:00:00.000Z',
    deadline: '2026-12-13T10:00:00.000Z',
    state: 'waiting' as const,
  };

  it('diz que a pausa espera o ponto seguro e que as etapas já não aceitam decisão', () => {
    const situation = runSituation({
      run: fakeRun({ pending: fakePending('pause') }),
      latest: fakeTimelineEntry({
        type: 'run.pause-requested.v1',
        occurredAt: '2026-12-10T12:00:00.000Z',
      }),
      canDecide: true,
    });

    expect(situation).toMatchObject({
      kind: 'pause-requested',
      title: 'Pausa solicitada',
      cause:
        'O processo pausa quando as etapas em curso chegarem a um ponto seguro. As etapas já não aceitam decisão.',
      nextAction:
        'Aguarde o ponto seguro: a seção lê de novo ao voltar para a aba.',
      lastChange: { at: '2026-12-10T12:00:00.000Z', text: 'Pausa pedida' },
    });
  });

  it('com o marco pedido ao quadro, diz que falta a resposta dele', () => {
    const situation = runSituation({
      run: fakeRun({
        pending: fakePending('pause'),
        activations: [WAITING_MILESTONE],
      }),
      canDecide: true,
    });

    expect(situation.cause).toBe(
      'O processo pausa quando as etapas em curso chegarem a um ponto seguro. As etapas já não aceitam decisão. Falta o quadro responder ao marco "Em análise".',
    );
  });

  it('com a espera por vaga do marco, diz que falta a resposta do quadro a esse marco', () => {
    const situation = runSituation({
      run: fakeRun({
        pending: fakePending('pause'),
        activations: [WAITING_MILESTONE],
      }),
      capacityWait: { ...MILESTONE_WAIT, milestone: 'Aprovado' },
      canDecide: true,
    });

    expect(situation.kind).toBe('pause-requested');
    expect(situation.cause).toContain(
      'Falta o quadro responder ao marco "Aprovado".',
    );
  });

  it('a pausa solicitada vale mais que a espera da etapa e que a espera por vaga', () => {
    const waitingPerson = runSituation({
      run: fakeRun({ pending: fakePending('pause') }),
      canDecide: true,
    });
    const waitingCapacity = runSituation({
      run: fakeRun({ pending: fakePending('pause') }),
      capacityWait: MILESTONE_WAIT,
      canDecide: true,
    });

    expect(waitingPerson.kind).toBe('pause-requested');
    expect(waitingCapacity.kind).toBe('pause-requested');
  });

  it('a retomada solicitada fica separada do processo pausado', () => {
    const resuming = runSituation({
      run: fakeRun({ lifecycle: 'paused', pending: fakePending('resume') }),
      canDecide: true,
    });
    const paused = runSituation({
      run: fakeRun({ lifecycle: 'paused' }),
      canDecide: true,
    });

    expect(resuming).toMatchObject({
      kind: 'resume-requested',
      title: 'Retomada solicitada',
      cause:
        'A retomada foi pedida e está a caminho do motor: as etapas voltam a aceitar decisão quando ela for aplicada.',
    });
    expect(paused.kind).toBe('paused');
  });

  it('o cancelamento pedido vale mais que a pausa solicitada', () => {
    const situation = runSituation({
      run: fakeRun({
        lifecycle: 'cancelling',
        pending: fakePending('cancel'),
      }),
      canDecide: true,
    });

    expect(situation.kind).toBe('cancelling');
  });
});

describe('runSituation: etapa parada num incidente', () => {
  const STOPPED = fakeIncidentActivation();

  it('diz que precisa de intervenção, com a causa do incidente lido, e manda resolver a quem tem a permissão', () => {
    const situation = runSituation({
      run: fakeRun({ activations: [STOPPED] }),
      canDecide: true,
      canResolveIncident: true,
      incidents: [fakeIncident({ cause: 'child-failed' })],
    });

    expect(situation).toMatchObject({
      kind: 'incident',
      title: 'Precisa de intervenção',
      cause:
        'A etapa "Revisar contrato" parou e espera uma pessoa resolver. A execução filha falhou ou foi cancelada.',
    });
    expect(situation.nextAction).toContain('Resolva a intervenção na tela');
  });

  it('sem o incidente lido, diz só que a etapa parou, e sem a permissão aponta quem resolve', () => {
    const situation = runSituation({
      run: fakeRun({ activations: [STOPPED] }),
      canDecide: true,
    });

    expect(situation.cause).toBe(
      'A etapa "Revisar contrato" parou e espera uma pessoa resolver.',
    );
    expect(situation.nextAction).toBe(
      'Quem pode gerir execuções neste espaço resolve a intervenção na tela "Intervenções".',
    );
  });

  it('vale mais que a etapa que espera uma pessoa e que o que mais está em espera', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [
          {
            ...WAITING_MILESTONE,
            taskId: 'run-1.a-2',
            stepName: 'Decidir',
            waiting: 'person',
          },
          STOPPED,
        ],
      }),
      canDecide: true,
    });

    expect(situation.kind).toBe('incident');
  });

  it('vale mais que a espera por vaga do mesmo processo, e guarda os instantes dela', () => {
    const situation = runSituation({
      run: fakeRun({ activations: [STOPPED] }),
      canDecide: true,
      capacityWait: {
        columnId: 'review',
        milestone: 'Em análise',
        runId: 'run-1',
        since: '2026-12-12T10:00:00.000Z',
        deadline: '2026-12-13T10:00:00.000Z',
        state: 'expired',
      },
    });

    expect(situation).toMatchObject({
      kind: 'incident',
      capacityWait: {
        since: '2026-12-12T10:00:00.000Z',
        deadline: '2026-12-13T10:00:00.000Z',
      },
    });
  });

  it('não guarda os instantes da espera por vaga de outra execução', () => {
    const situation = runSituation({
      run: fakeRun({ activations: [STOPPED] }),
      canDecide: true,
      capacityWait: {
        columnId: 'review',
        milestone: 'Em análise',
        runId: 'run-9',
        since: '2026-12-12T10:00:00.000Z',
        deadline: '2026-12-13T10:00:00.000Z',
        state: 'expired',
      },
    });

    expect(situation.capacityWait).toBeUndefined();
  });

  it('a pausa, a retomada e o cancelamento valem mais que a etapa parada', () => {
    const run = (overrides: Partial<RunData>) =>
      runSituation({
        run: fakeRun({ activations: [STOPPED], ...overrides }),
        canDecide: true,
      }).kind;

    expect(run({ lifecycle: 'paused' })).toBe('paused');
    expect(run({ pending: fakePending('pause') })).toBe('pause-requested');
    expect(run({ lifecycle: 'cancelling' })).toBe('cancelling');
  });
});

describe('runSituation: processo cancelado que desfaz etapas', () => {
  const CANCELLING = {
    lifecycle: 'cancelling',
    pending: fakePending('cancel'),
  } as const;

  it('diz que desfaz etapas, quantas faltam e quais, em vez de só "Cancelamento pedido"', () => {
    const situation = runSituation({
      run: fakeRun({
        ...CANCELLING,
        activations: [
          fakeCompensationActivation({
            activationId: 'token-7',
            stepName: 'Desfazer: Pagar',
          }),
          fakeCompensationActivation({
            stepName: 'Desfazer: Revisar contrato',
          }),
        ],
      }),
      canDecide: true,
    });

    expect(situation).toMatchObject({
      kind: 'compensating',
      title: 'Desfazendo etapas',
      cause:
        'O processo foi cancelado e desfaz as etapas já concluídas, da última para a primeira. A desfazer agora: 2 etapas ("Desfazer: Pagar" e "Desfazer: Revisar contrato").',
    });
    expect(situation.nextAction).toContain('Conclua cada tarefa "Desfazer"');
  });

  it('com uma só compensação, diz uma etapa, e com o nome da etapa original também', () => {
    const situation = runSituation({
      run: fakeRun({
        ...CANCELLING,
        activations: [fakeCompensationActivation({ stepName: 'Pagar' })],
      }),
      canDecide: false,
    });

    expect(situation.cause).toContain(
      'A desfazer agora: 1 etapa ("Desfazer: Pagar").',
    );
    expect(situation.nextAction).toBe(
      'Quem responde por cada tarefa "Desfazer" a conclui: o processo fecha como cancelado quando a última terminar.',
    );
  });

  it('com mais de duas, junta os nomes com vírgula e "e"', () => {
    const situation = runSituation({
      run: fakeRun({
        ...CANCELLING,
        activations: ['A', 'B', 'C'].map((name) =>
          fakeCompensationActivation({
            activationId: `token-${name}`,
            stepName: name,
          }),
        ),
      }),
      canDecide: true,
    });

    expect(situation.cause).toContain(
      '3 etapas ("Desfazer: A", "Desfazer: B" e "Desfazer: C")',
    );
  });

  it('sem compensação em aberto, o cancelamento segue dito como "Cancelamento pedido"', () => {
    const situation = runSituation({
      run: fakeRun({ ...CANCELLING, activations: [] }),
      canDecide: true,
    });

    expect(situation).toMatchObject({
      kind: 'cancelling',
      title: 'Cancelamento pedido',
    });
  });
});

describe('runSituation: etapa que executa uma atividade', () => {
  it('diz que executa uma atividade e que a etapa segue sozinha', () => {
    const situation = runSituation({
      run: fakeRun({ activations: [fakeActivityActivation()] }),
      canDecide: true,
    });

    expect(situation).toMatchObject({
      kind: 'running-activity',
      title: 'Executando uma atividade',
      cause: 'A etapa "Avisar o fornecedor" executa uma atividade automática.',
    });
    expect(situation.nextAction).toContain('segue sozinha');
  });

  it('com várias etapas, fala no plural', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [
          fakeActivityActivation(),
          fakeActivityActivation({
            activationId: 'token-6',
            step: 'activity-2',
            stepName: 'Avisar o cliente',
          }),
        ],
      }),
      canDecide: true,
    });

    expect(situation.cause).toBe(
      'As etapas "Avisar o fornecedor" e "Avisar o cliente" executam atividades automáticas.',
    );
  });

  it('vale menos que a etapa que espera uma pessoa e que a parada num incidente', () => {
    const person = runSituation({
      run: fakeRun({
        activations: [PERSON_STEP, fakeActivityActivation()],
      }),
      canDecide: true,
    });
    const stopped = runSituation({
      run: fakeRun({
        activations: [fakeIncidentActivation(), fakeActivityActivation()],
      }),
      canDecide: true,
    });

    expect(person.kind).toBe('waiting-decision');
    expect(stopped.kind).toBe('incident');
  });

  it('pausada, a situação é a pausa, e não a atividade', () => {
    const situation = runSituation({
      run: fakeRun({
        lifecycle: 'paused',
        activations: [fakeActivityActivation()],
      }),
      canDecide: true,
    });

    expect(situation.kind).toBe('paused');
  });
});

describe('runSituation: incidente de atividade', () => {
  it('diz o motivo da falha da atividade que o incidente lido traz', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [
          fakeIncidentActivation({ stepName: 'Avisar o fornecedor' }),
        ],
      }),
      canDecide: true,
      canResolveIncident: true,
      incidents: [
        fakeIncident({
          cause: 'activity-failed',
          detail: { code: 'secret_missing' },
        }),
      ],
    });

    expect(situation).toMatchObject({
      kind: 'incident',
      cause:
        'A etapa "Avisar o fornecedor" parou e espera uma pessoa resolver. A atividade automática falhou e não será repetida sozinha. A conexão não tem o segredo configurado.',
    });
  });

  it('manda conferir no destino quando não se sabe se o efeito aconteceu', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [
          fakeIncidentActivation({ stepName: 'Avisar o fornecedor' }),
        ],
      }),
      canDecide: true,
      incidents: [fakeIncident({ cause: 'uncertain-effect' })],
    });

    expect(situation.cause).toBe(
      'A etapa "Avisar o fornecedor" parou e espera uma pessoa resolver. Não se sabe se o efeito aconteceu: confira no destino antes de repetir.',
    );
  });

  it('não diz que a etapa parou quando só a repetição do evento de borda parou', () => {
    const situation = runSituation({
      run: fakeRun({
        activations: [fakeIncidentActivation({ stepName: 'Analisar pedido' })],
      }),
      canDecide: true,
      incidents: [fakeIncident({ cause: 'history-limit' })],
    });

    expect(situation.cause).toBe(
      'A etapa "Analisar pedido" espera uma pessoa resolver a intervenção. Um evento de borda parou de se repetir: o histórico desta execução está perto do limite. A atividade continua.',
    );
  });
});
