import type { BlockData } from './blocks';
import { boundaryTrigger, currentBoundary } from './boundary';
import {
  EMPTY_DECLARATIONS,
  type EventDefinition,
  type TimerEventDefinition,
} from './declarations';
import type { ProcessDocument } from './document';
import { parseDocument, serializeDocument } from './draft';
import { block } from './test-graph';

function boundary(data: Partial<BlockData>) {
  return block({ id: 'borda', type: 'exception', data });
}

const TIMER: TimerEventDefinition = {
  id: 'd',
  type: 'timer',
  timeDuration: 'P2D',
};

interface ReopenParams {
  readonly data: Partial<BlockData>;
  readonly reusable?: readonly EventDefinition[];
}

function reopen({ data, reusable = [] }: ReopenParams) {
  const document: ProcessDocument = {
    version: 2,
    lanes: [],
    graph: {
      nodes: [
        block({ id: 'task', type: 'human-task' }),
        { ...boundary(data), parentId: 'task' },
      ],
      edges: [],
    },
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
    data: reopened.document.graph.nodes[1]?.data,
    savedAgain: serializeDocument(reopened.document),
  };
}

describe('boundaryTrigger', () => {
  it('só a borda sem definição leva o gatilho de erro', () => {
    expect(boundaryTrigger({})).toEqual({ exceptionTrigger: 'error' });
    expect(boundaryTrigger({ eventDefinitions: [] })).toEqual({
      exceptionTrigger: 'error',
    });
    expect(boundaryTrigger({ eventDefinitions: [TIMER] })).toEqual({
      exceptionTrigger: undefined,
    });
    expect(boundaryTrigger({ eventDefinitionRefs: ['r'] })).toEqual({
      exceptionTrigger: undefined,
    });
  });
});

describe('currentBoundary', () => {
  it('troca o prazo do formato anterior por uma definição de tempo', () => {
    const converted = currentBoundary(
      boundary({
        exceptionTrigger: 'timeout',
        timeout: { amount: 2, unit: 'days' },
        interrupting: false,
      }),
    );

    expect(converted.data).toEqual({
      label: 'borda',
      interrupting: false,
      eventDefinitions: [
        { id: 'borda-timer', type: 'timer', timeDuration: 'P2D' },
      ],
    });
  });

  it('mantém sem tempo a borda de prazo que não o tinha, para a validação apontar', () => {
    const converted = currentBoundary(
      boundary({ exceptionTrigger: 'timeout' }),
    );

    expect(converted.data.eventDefinitions).toEqual([
      { id: 'borda-timer', type: 'timer' },
    ]);
  });

  it('guarda as definições que já existiam ao lado do prazo', () => {
    const converted = currentBoundary(
      boundary({
        exceptionTrigger: 'timeout',
        timeout: { amount: 1, unit: 'hours' },
        eventDefinitions: [{ id: 's', type: 'signal' }],
      }),
    );

    expect(converted.data.eventDefinitions).toEqual([
      { id: 's', type: 'signal' },
      { id: 'borda-timer', type: 'timer', timeDuration: 'PT1H' },
    ]);
  });

  it('tira o gatilho de erro da borda que já tem definição, e o deixa na que não tem', () => {
    const defined = boundary({
      exceptionTrigger: 'error',
      eventDefinitions: [{ id: 'e', type: 'error' }],
    });
    const plain = boundary({ exceptionTrigger: 'error' });

    expect(currentBoundary(defined).data).toEqual({
      label: 'borda',
      eventDefinitions: [{ id: 'e', type: 'error' }],
    });
    expect(currentBoundary(plain)).toBe(plain);
  });

  it('não mexe na borda no formato atual nem nos outros blocos', () => {
    const current = boundary({ eventDefinitions: [TIMER] });
    const task = block({ id: 't', type: 'task' });

    expect(currentBoundary(current)).toBe(current);
    expect(currentBoundary(task)).toBe(task);
  });
});

describe('a definição de tempo no documento', () => {
  it.each([
    [{ timeDuration: 'P2D' }],
    [{ timeDuration: 'P1M2DT3H' }],
    [{ timeDate: '2027-01-31T18:00:00-03:00' }],
    [{ timeDate: '2027-01-31T18:00' }],
    [{ timeCycle: 'R/PT1H' }],
    [{ timeCycle: 'R3/P1D/2027-01-31T18:00:00Z' }],
    [{ timeDuration: '"P" + string(int(etapas.pedido.prazo)) + "D"' }],
    [{ timeDuration: 'P1D', timeDate: '2027-01-31T18:00:00Z' }],
    [{ documentation: [{ text: 'Cobrar o gerente' }], timeDuration: 'P1D' }],
  ])('volta como foi gravada: %j', (time) => {
    const definition = { id: 'd', type: 'timer' as const, ...time };
    const { data, saved, savedAgain } = reopen({
      data: { eventDefinitions: [definition], interrupting: false },
    });

    expect(data?.eventDefinitions).toEqual([definition]);
    expect(JSON.parse(savedAgain)).toEqual(JSON.parse(saved));
  });

  it('volta também quando é reutilizável e a borda só a refere', () => {
    const { reopened, data, saved, savedAgain } = reopen({
      data: { eventDefinitionRefs: ['d'] },
      reusable: [TIMER],
    });

    expect(reopened.document.declarations?.eventDefinitions).toEqual([TIMER]);
    expect(data?.eventDefinitionRefs).toEqual(['d']);
    expect(JSON.parse(savedAgain)).toEqual(JSON.parse(saved));
  });

  it('abre o desenho com o prazo antigo no formato novo, sempre com o mesmo texto', () => {
    const old = {
      exceptionTrigger: 'timeout',
      timeout: { amount: 4, unit: 'hours' },
      interrupting: true,
    } as const;
    const first = reopen({ data: old });
    const second = reopen({ data: old });

    expect(first.data).toEqual({
      label: 'borda',
      interrupting: true,
      eventDefinitions: [
        { id: 'borda-timer', type: 'timer', timeDuration: 'PT4H' },
      ],
    });
    expect(first.reopened.adjusted).toBe(0);
    expect(first.savedAgain).toBe(second.savedAgain);
    expect(first.savedAgain).not.toContain('exceptionTrigger');
  });
});
