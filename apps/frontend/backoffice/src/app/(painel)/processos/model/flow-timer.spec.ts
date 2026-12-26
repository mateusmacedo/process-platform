import type { BlockData } from './blocks';
import {
  EMPTY_DECLARATIONS,
  type EventDefinition,
  type TimerEventDefinition,
} from './declarations';
import type { ProcessDocument } from './document';
import { parseDocument, serializeDocument } from './draft';
import { currentTimer } from './flow-timer';
import { block } from './test-graph';

function timer(data: Partial<BlockData>) {
  return block({ id: 'espera', type: 'timer', data });
}

const TWO_DAYS: TimerEventDefinition = {
  id: 'd',
  type: 'timer',
  timeDuration: 'P2D',
};

interface ReopenParams {
  readonly type: 'timer' | 'wait-event' | 'throw-event' | 'end';
  readonly data: Partial<BlockData>;
  readonly reusable?: readonly EventDefinition[];
}

function reopen({ type, data, reusable = [] }: ReopenParams) {
  const document: ProcessDocument = {
    version: 2,
    lanes: [],
    graph: { nodes: [block({ id: 'espera', type, data })], edges: [] },
    declarations: { ...EMPTY_DECLARATIONS, eventDefinitions: reusable },
  };
  const saved = serializeDocument(document);
  const reopened = parseDocument(saved);
  if (reopened === null) {
    throw new Error('documento ilegível');
  }
  return {
    saved,
    reopened,
    data: reopened.document.graph.nodes[0]?.data,
    savedAgain: serializeDocument(reopened.document),
  };
}

describe('currentTimer', () => {
  it('troca a duração do formato anterior por uma definição de tempo', () => {
    const converted = currentTimer(
      timer({
        timerMode: 'duration',
        duration: { amount: 2, unit: 'days' },
        milestone: 'Aguardando',
      }),
    );

    expect(converted.data).toEqual({
      label: 'espera',
      milestone: 'Aguardando',
      eventDefinitions: [
        { id: 'espera-timer', type: 'timer', timeDuration: 'P2D' },
      ],
    });
  });

  it('lê como duração o bloco que não dizia o tipo de espera', () => {
    const converted = currentTimer(
      timer({ duration: { amount: 3, unit: 'hours' } }),
    );

    expect(converted.data.eventDefinitions).toEqual([
      { id: 'espera-timer', type: 'timer', timeDuration: 'PT3H' },
    ]);
  });

  it.each(['2026-12-01T09:00-03:00', '2026-12-01T09:00'])(
    'leva a data %s como está, sem escolher um fuso para ela',
    (until) => {
      const converted = currentTimer(timer({ timerMode: 'until', until }));

      expect(converted.data).toEqual({
        label: 'espera',
        eventDefinitions: [
          { id: 'espera-timer', type: 'timer', timeDate: until },
        ],
      });
    },
  );

  it('usa só o campo do tipo de espera escolhido', () => {
    const converted = currentTimer(
      timer({
        timerMode: 'until',
        until: '2026-12-01T09:00Z',
        duration: { amount: 1, unit: 'hours' },
      }),
    );

    expect(converted.data.eventDefinitions).toEqual([
      { id: 'espera-timer', type: 'timer', timeDate: '2026-12-01T09:00Z' },
    ]);
  });

  it.each(['until', 'duration'] as const)(
    'mantém sem tempo a espera %s que não o tinha, para a validação apontar',
    (timerMode) => {
      expect(currentTimer(timer({ timerMode })).data.eventDefinitions).toEqual([
        { id: 'espera-timer', type: 'timer' },
      ]);
    },
  );

  it('fica com a definição quando os dois formatos vêm juntos', () => {
    const converted = currentTimer(
      timer({
        timerMode: 'duration',
        duration: { amount: 1, unit: 'hours' },
        eventDefinitions: [TWO_DAYS],
      }),
    );

    expect(converted.data).toEqual({
      label: 'espera',
      eventDefinitions: [TWO_DAYS],
    });
  });

  it('não mexe no bloco no formato atual, no que não tem tempo nem nos outros', () => {
    const current = timer({ eventDefinitions: [TWO_DAYS] });
    const empty = timer({});
    const wait = block({
      id: 'e',
      type: 'wait-event',
      data: { deadline: { amount: 1, unit: 'days' } },
    });

    expect(currentTimer(current)).toBe(current);
    expect(currentTimer(empty)).toBe(empty);
    expect(currentTimer(wait)).toBe(wait);
  });
});

describe('os eventos do fluxo no documento', () => {
  it('abre o tempo antigo no formato novo, sem ajuste e sempre com o mesmo texto', () => {
    const data = {
      timerMode: 'duration',
      duration: { amount: 4, unit: 'hours' },
    } as const;
    const first = reopen({ type: 'timer', data });
    const second = reopen({ type: 'timer', data });

    expect(first.data).toEqual({
      label: 'espera',
      eventDefinitions: [
        { id: 'espera-timer', type: 'timer', timeDuration: 'PT4H' },
      ],
    });
    expect(first.reopened.adjusted).toBe(0);
    expect(first.savedAgain).toBe(second.savedAgain);
    expect(first.savedAgain).not.toContain('timerMode');
  });

  it('abre e grava como estava o prazo da espera, que é da plataforma', () => {
    const data = {
      eventName: 'Pagamento confirmado',
      deadline: { amount: 2, unit: 'days' },
    } as const;
    const {
      data: read,
      saved,
      savedAgain,
    } = reopen({
      type: 'wait-event',
      data,
    });

    expect(read).toEqual({ label: 'espera', ...data });
    expect(savedAgain).toBe(saved);
  });

  it.each([
    ['timer', [TWO_DAYS]],
    ['timer', [{ id: 'd', type: 'timer', timeCycle: 'R/P1D' }]],
    ['wait-event', [TWO_DAYS]],
    ['wait-event', [{ id: 'd', type: 'message', messageRef: 'm' }]],
    ['throw-event', [{ id: 'd', type: 'signal', signalRef: 's' }]],
    ['end', [{ id: 'd', type: 'terminate' }]],
    [
      'end',
      [
        { id: 'a', type: 'message', messageRef: 'm' },
        { id: 'b', type: 'terminate' },
      ],
    ],
  ] as const)('grava como leu a definição de %s: %j', (type, definitions) => {
    const { data, reopened, saved, savedAgain } = reopen({
      type,
      data: { eventDefinitions: definitions, milestone: 'Separação' },
    });

    expect(data).toMatchObject({ eventDefinitions: definitions });
    expect(reopened.adjusted).toBe(0);
    expect(JSON.parse(savedAgain)).toEqual(JSON.parse(saved));
  });

  it('grava como leu o término e o tempo reutilizáveis', () => {
    const reusable: readonly EventDefinition[] = [
      TWO_DAYS,
      { id: 't', type: 'terminate' },
    ];
    const { data, reopened, saved, savedAgain } = reopen({
      type: 'end',
      data: { eventDefinitionRefs: ['t'] },
      reusable,
    });

    expect(reopened.document.declarations?.eventDefinitions).toEqual(reusable);
    expect(data?.eventDefinitionRefs).toEqual(['t']);
    expect(savedAgain).toBe(saved);
  });
});
