import {
  FLOW_EFFECT_READERS,
  toFlowTimer,
} from './process-simulation-flow-readers';
import { toSimulationResult } from './process-simulation-readers';

const readTermination = FLOW_EFFECT_READERS['scope-terminated'];

describe('toFlowTimer', () => {
  it('lê o tempo da etapa, com o que falta vazio', () => {
    expect(
      toFlowTimer({ timeDate: null, timeDuration: 'P2D', timeCycle: null }),
    ).toEqual({ timeDate: null, timeDuration: 'P2D', timeCycle: null });
    expect(toFlowTimer({ timeCycle: 'R/P1D' })).toEqual({
      timeDate: null,
      timeDuration: null,
      timeCycle: 'R/P1D',
    });
  });

  it.each([null, undefined, 'P2D'])('fica sem tempo com %j', (value) => {
    expect(toFlowTimer(value)).toBeUndefined();
  });
});

describe('scope-terminated', () => {
  it('lê o nível, o Fim e o que saiu', () => {
    expect(
      readTermination({
        type: 'scope-terminated',
        scope: 'conferencia',
        step: 'conferencia/fim',
        name: 'Recusado',
        cancelledActivities: ['conferencia/cobrar'],
        cancelledSteps: 2,
        cancelledItems: 3,
        droppedArrivals: 1,
      }),
    ).toEqual({
      type: 'scope-terminated',
      scope: 'conferencia',
      step: 'conferencia/fim',
      name: 'Recusado',
      cancelledActivities: ['conferencia/cobrar'],
      cancelledSteps: 2,
      cancelledItems: 3,
      droppedArrivals: 1,
    });
  });

  it('sem o nível, é o término do processo inteiro, e a contagem que falta vale zero', () => {
    expect(
      readTermination({ type: 'scope-terminated', scope: null, step: 'fim' }),
    ).toEqual({
      type: 'scope-terminated',
      scope: null,
      step: 'fim',
      name: 'fim',
      cancelledActivities: [],
      cancelledSteps: 0,
      cancelledItems: 0,
      droppedArrivals: 0,
    });
  });

  it('recusa o término sem o Fim', () => {
    expect(readTermination({ type: 'scope-terminated' })).toBeNull();
  });
});

describe('toSimulationResult com eventos do fluxo', () => {
  it('leva o término para a trilha e o tempo para a etapa aberta', () => {
    const result = toSimulationResult({
      status: 'running',
      outcome: null,
      applied: 0,
      trail: [{ type: 'scope-terminated', scope: null, step: 'fim' }],
      open: [
        {
          token: 't-1',
          step: 'esperar',
          kind: 'timer',
          name: 'Esperar',
          within: [],
          state: 'pending',
          waiting: 'time',
          resolution: 'complete',
          choices: [],
          multiple: false,
          exceptions: [],
          fields: [],
          initialValues: {},
          role: null,
          times: {
            dueIn: null,
            deadline: null,
            duration: null,
            until: null,
            timer: { timeDate: null, timeDuration: 'P2D', timeCycle: null },
          },
        },
      ],
      states: {},
      takenExits: [],
      issues: [],
    });

    expect(result?.trail).toMatchObject([
      { type: 'scope-terminated', step: 'fim' },
    ]);
    expect(result?.open[0].times.timer?.timeDuration).toBe('P2D');
  });
});
