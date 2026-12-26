import type { SimulationResult } from '@/shared/api/process-simulation-contract';

import { simulationStepDetails } from './simulation-step-details';
import { openStep, resultOf } from './simulation-test-kit';
import type { DocumentStep } from './viewer/document-steps';

/** O desenho start > a > b > end, como o diagrama o lê. */
const LINEAR: readonly DocumentStep[] = [
  { stepRef: 'start', label: 'start', kind: 'start' },
  { stepRef: 'a', label: 'a', kind: 'task' },
  { stepRef: 'b', label: 'b', kind: 'task' },
  { stepRef: 'end', label: 'end', kind: 'end' },
];

/** O desenho start > sub[check] > end. */
const NESTED: readonly DocumentStep[] = [
  { stepRef: 'start', label: 'start', kind: 'start' },
  { stepRef: 'sub', label: 'sub', kind: 'subprocess' },
  { stepRef: 'sub/check', label: 'check', kind: 'task' },
  { stepRef: 'end', label: 'end', kind: 'end' },
];

const ANSWERED_A: SimulationResult = resultOf({
  applied: 1,
  trail: [
    { type: 'process-started' },
    {
      type: 'step-opened',
      step: 'a',
      token: 't1',
      kind: 'task',
      name: 'a',
      waiting: 'person',
    },
    {
      type: 'step-resolved',
      step: 'a',
      name: 'a',
      by: 'person',
      exits: [],
      entries: [{ label: 'Volumes', text: '3' }],
      note: 'Conferido',
    },
    {
      type: 'step-opened',
      step: 'b',
      token: 't2',
      kind: 'task',
      name: 'b',
      waiting: 'person',
    },
  ],
  states: new Map([
    ['start', 'done'],
    ['a', 'done'],
    ['b', 'active'],
  ]),
});

describe('simulationStepDetails', () => {
  it('junta, por etapa, o estado da resposta, os dados e os registros da trilha', () => {
    const details = simulationStepDetails({
      steps: LINEAR,
      result: ANSWERED_A,
    });

    const answered = details.get('a');
    expect(answered?.name).toBe('a');
    expect(answered?.state).toBe('done');
    expect(answered?.entries).toEqual([
      { label: 'Volumes', value: '3' },
      { label: 'Observação', value: 'Conferido' },
    ]);
    expect(answered?.events).toMatchObject([
      { kind: 'step', stepRef: 'a', note: 'Conferido' },
    ]);
  });

  it('traz a etapa aberta só com o estado e a que a simulação não alcançou sem nada', () => {
    const details = simulationStepDetails({
      steps: LINEAR,
      result: ANSWERED_A,
    });

    expect(details.get('b')).toMatchObject({
      state: 'active',
      entries: [],
      events: [],
    });
    expect(details.get('start')).toMatchObject({ state: 'done', events: [] });
    const unreached = details.get('end');
    expect(unreached).toMatchObject({ entries: [], events: [] });
    expect(unreached?.state).toBeUndefined();
  });

  it('registra no Início o evento que começou e, na corrida, quem ocorreu e quem saiu', () => {
    const details = simulationStepDetails({
      steps: LINEAR,
      result: resultOf({
        trail: [
          {
            type: 'process-started',
            at: {
              step: 'start',
              name: 'Início',
              event: { kind: 'signal', eventName: 'pago' },
            },
          },
          {
            type: 'event-race-decided',
            step: 'a',
            name: 'a',
            winner: 'b',
            winnerName: 'b',
            lost: [{ step: 'end', name: 'Fim' }],
          },
        ],
      }),
    });

    expect(details.get('start')?.events).toMatchObject([
      { kind: 'started', detail: 'Sinal pago' },
    ]);
    expect(details.get('a')?.events).toMatchObject([
      { kind: 'race-won', detail: 'b' },
    ]);
    expect(details.get('end')?.events).toMatchObject([
      { kind: 'race-lost', detail: 'b ocorreu primeiro' },
    ]);
  });

  it('traz os itens do "para cada" das fichas abertas na etapa delas', () => {
    const item = { step: 'b', kind: 'for-each', waiting: 'activity' as const };
    const details = simulationStepDetails({
      steps: LINEAR,
      result: resultOf({
        open: [
          openStep({ ...item, token: 't1', item: { index: 0, value: 'A' } }),
          openStep({ ...item, token: 't2', item: { index: 1, value: 'B' } }),
          openStep({ token: 't3', step: 'a' }),
        ],
        progress: new Map([['b', { done: 1, total: 3 }]]),
      }),
    });

    expect(details.get('b')?.openItems).toEqual([
      { index: 0, value: 'A' },
      { index: 1, value: 'B' },
    ]);
    expect(details.get('b')?.progress).toEqual({ done: 1, total: 3 });
    expect(details.get('a')?.openItems).toBeUndefined();
    expect(details.get('a')?.progress).toBeUndefined();
  });

  it('diz o caminho de uma decisão, com a regra do caminho padrão', () => {
    const result = resultOf({
      trail: [
        {
          type: 'decision-taken',
          step: 'a',
          name: 'a',
          exits: [{ id: 'yes', name: 'Sim', condition: null }],
          byDefault: true,
        },
      ],
      states: new Map([['a', 'done']]),
    });

    const decided = simulationStepDetails({ steps: LINEAR, result }).get('a');

    expect(decided?.entries).toEqual([
      { label: 'Caminho seguido', value: 'Sim' },
    ]);
    expect(decided?.events).toMatchObject([
      { kind: 'choice', detail: 'Sim (caminho padrão)' },
    ]);
  });

  it('registra cada passagem pelo Laço, com o limite atingido, e a parada do ciclo', () => {
    const result = resultOf({
      trail: [
        {
          type: 'loop-passed',
          step: 'a',
          name: 'a',
          pass: 1,
          maxPasses: 2,
          exhausted: false,
        },
        {
          type: 'loop-passed',
          step: 'a',
          name: 'a',
          pass: 3,
          maxPasses: 2,
          exhausted: true,
        },
        { type: 'cycle-stopped', step: 'a', name: 'a', maxPasses: 100 },
      ],
      states: new Map([['a', 'done']]),
    });

    const loop = simulationStepDetails({ steps: LINEAR, result }).get('a');

    expect(loop?.events).toMatchObject([
      { kind: 'loop', detail: 'passagem 1 de 2' },
      { kind: 'loop', detail: 'limite atingido depois de 2 passagens' },
      { kind: 'loop', detail: 'ciclo parado depois de 100 passagens' },
    ]);
  });

  it('registra o evento de borda que uma pessoa acionou e o que o tempo disparou', () => {
    const result = resultOf({
      trail: [
        {
          type: 'exception-raised',
          step: 'a',
          name: 'a',
          exception: 'b1',
          exceptionName: 'Faltou',
          interrupting: false,
          byPerson: true,
          note: 'Sem estoque',
        },
        {
          type: 'boundary-timer-armed',
          step: 'a',
          token: 't1',
          exception: 'b2',
          exceptionName: 'Avisar',
          timeDate: null,
          timeDuration: null,
          timeCycle: 'R3/P1D',
          occurrence: 1,
        },
        {
          type: 'boundary-triggered',
          step: 'a',
          name: 'a',
          exception: 'b2',
          exceptionName: 'Avisar',
          interrupting: false,
          cancelledActivities: [],
          cancelledItems: 0,
          occurrence: 1,
        },
      ],
      states: new Map([['a', 'active']]),
    });

    const step = simulationStepDetails({ steps: LINEAR, result }).get('a');

    expect(step?.events).toMatchObject([
      { kind: 'event', detail: 'Faltou', note: 'Sem estoque' },
      {
        kind: 'boundary-triggered',
        detail: 'Avisar pelo tempo, ocorrência 1',
      },
    ]);
  });

  it('chama de parecer a observação da aprovação', () => {
    const steps: readonly DocumentStep[] = [
      { stepRef: 'start', label: 'start', kind: 'start' },
      { stepRef: 'review', label: 'review', kind: 'approval' },
      { stepRef: 'end', label: 'end', kind: 'end' },
    ];
    const result = resultOf({
      trail: [
        {
          type: 'step-resolved',
          step: 'review',
          name: 'review',
          by: 'person',
          exits: [{ id: 'approved', name: 'Aprovado', condition: null }],
          entries: [],
          note: 'De acordo',
        },
      ],
      states: new Map([['review', 'done']]),
    });

    const review = simulationStepDetails({ steps, result }).get('review');

    expect(review?.entries).toEqual([
      { label: 'Caminho seguido', value: 'Aprovado' },
      { label: 'Parecer', value: 'De acordo' },
    ]);
  });

  it('põe as entradas e as saídas do subprocesso nele e o que sai de dentro na etapa interna', () => {
    const result = resultOf({
      trail: [
        {
          type: 'subprocess-entered',
          step: 'sub',
          name: 'sub',
          inputs: { valor: 1500 },
        },
        {
          type: 'step-resolved',
          step: 'sub/check',
          name: 'check',
          by: 'person',
          exits: [],
          entries: [{ label: 'Conferido', text: 'Sim' }],
          note: null,
        },
        {
          type: 'subprocess-finished',
          step: 'sub',
          name: 'sub',
          outputs: { total: 1500 },
        },
      ],
      states: new Map([
        ['sub', 'done'],
        ['sub/check', 'done'],
      ]),
    });

    const details = simulationStepDetails({ steps: NESTED, result });

    expect(details.get('sub')?.entries).toEqual([
      { label: 'Entrada: valor', value: '1500' },
      { label: 'total', value: '1500' },
    ]);
    expect(details.get('sub/check')).toMatchObject({
      name: 'check',
      state: 'done',
      entries: [{ label: 'Conferido', value: 'Sim' }],
    });
  });

  it('fica com a última conclusão da etapa quando o processo volta a ela', () => {
    const resolved = (text: string) =>
      ({
        type: 'step-resolved',
        step: 'a',
        name: 'a',
        by: 'person',
        exits: [],
        entries: [{ label: 'Volumes', text }],
        note: null,
      }) as const;
    const result = resultOf({
      trail: [resolved('3'), resolved('5')],
      states: new Map([['a', 'done']]),
    });

    const details = simulationStepDetails({ steps: LINEAR, result });

    expect(details.get('a')?.entries).toEqual([
      { label: 'Volumes', value: '5' },
    ]);
    expect(details.get('a')?.events).toHaveLength(2);
  });
});

describe('simulationStepDetails: erros', () => {
  it('registra o erro lançado, capturado e sem captura na etapa', () => {
    const error = {
      step: 'a',
      name: 'a',
      errorName: 'Recusado',
      errorCode: 'REC',
    };
    const result = resultOf({
      trail: [
        { ...error, type: 'error-thrown', origin: 'activity' },
        {
          type: 'error-caught',
          step: 'a',
          name: 'a',
          exception: 'borda',
          exceptionName: 'Recusa',
          errorCode: 'REC',
        },
        { ...error, type: 'error-unresolved', token: 't1', origin: 'activity' },
        {
          type: 'error-propagated',
          errorName: 'Recusado',
          errorCode: null,
          values: {},
        },
      ],
    });

    const details = simulationStepDetails({ steps: LINEAR, result });

    expect(
      details.get('a')?.events.map((event) => [event.kind, event.detail]),
    ).toEqual([
      ['error-thrown', 'Recusado (REC)'],
      ['error-caught', 'pela borda Recusa'],
      ['rule', 'Recusado (REC) sem captura'],
    ]);
  });
});

describe('simulationStepDetails: mensagens', () => {
  it('registra a enviada, a capturada e os campos que ficaram de fora, sem as esperas nem as chaves', () => {
    const onStep = { step: 'a', name: 'a', messageName: 'pedido' };
    const wait = { step: 'a', token: 't1', messageName: 'pedido' };
    const details = simulationStepDetails({
      steps: LINEAR,
      result: resultOf({
        trail: [
          { ...wait, type: 'message-wait-opened', exception: null },
          { ...onStep, type: 'message-sent', values: {} },
          {
            ...onStep,
            type: 'correlation-updated',
            key: 'k-1',
            keyName: 'Pedido',
            origin: 'sent',
          },
          {
            type: 'correlation-updated',
            key: 'k-2',
            keyName: 'Cliente',
            origin: 'context',
          },
          {
            ...onStep,
            type: 'message-caught',
            exception: 'x',
            exceptionName: 'Cancelado',
            interrupting: true,
            cancelledActivities: [],
          },
          { ...onStep, type: 'message-mismatched', fields: ['valor'] },
          { ...wait, type: 'message-wait-closed', exception: null },
        ],
      }),
    });

    expect(details.get('a')?.events).toMatchObject([
      { kind: 'message-sent', detail: 'pedido' },
      { kind: 'message-caught', detail: 'pedido pela borda Cancelado' },
      {
        kind: 'rule',
        detail:
          'a mensagem pedido trouxe campos que não servem à estrutura dela: valor',
      },
    ]);
  });
});

describe('simulationStepDetails: término', () => {
  it('registra no Fim o que ele encerrou', () => {
    const details = simulationStepDetails({
      steps: LINEAR,
      result: resultOf({
        trail: [
          {
            type: 'scope-terminated',
            scope: null,
            step: 'end',
            name: 'end',
            cancelledActivities: [],
            cancelledSteps: 1,
            cancelledItems: 0,
            droppedArrivals: 1,
          },
        ],
      }),
    });

    expect(details.get('end')?.events).toMatchObject([
      {
        kind: 'terminated',
        detail:
          '1 etapa aberta foi encerrada. 1 caminho que estava a caminho da próxima etapa não seguiu.',
      },
    ]);
  });
});
