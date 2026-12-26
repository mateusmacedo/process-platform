import { toOpenBoundaryTimer } from './process-simulation-boundary-readers';
import { toSimulationResult } from './process-simulation-readers';
import { toTrail } from './process-simulation-trail-readers';

const NO_TIME = {
  timeDate: null,
  timeDuration: null,
  timeCycle: null,
  occurrence: null,
};

const armed = {
  type: 'boundary-timer-armed',
  step: 'aprovar',
  token: 't1',
  exception: 'b1',
  exceptionName: 'Avisar o gerente',
  ...NO_TIME,
  timeCycle: 'R3/P1D',
  occurrence: 1,
};
const triggered = {
  type: 'boundary-triggered',
  step: 'aprovar',
  name: 'Aprovar',
  exception: 'b1',
  exceptionName: 'Avisar o gerente',
  interrupting: false,
  cancelledActivities: ['a1'],
  cancelledItems: 2,
  occurrence: 1,
};

describe('trilha do relógio de borda', () => {
  it('lê os três acontecimentos', () => {
    const trail = toTrail([
      armed,
      {
        type: 'boundary-timer-carried',
        step: 'aprovar',
        token: 't2',
        exception: 'b1',
        previousToken: 't1',
      },
      { ...triggered, token: 't2', trigger: 'timer' },
    ]);

    expect(trail).toEqual([
      armed,
      {
        type: 'boundary-timer-carried',
        step: 'aprovar',
        token: 't2',
        exception: 'b1',
      },
      triggered,
    ]);
  });

  it('aceita o que o serviço omite: o nome sai do endereço, e não há item cancelado nem ocorrência', () => {
    const trail = toTrail([
      {
        type: 'boundary-timer-armed',
        step: 'a',
        token: 't1',
        exception: 'b1',
        timeDuration: 'PT1H',
      },
      { type: 'boundary-triggered', step: 'a', exception: 'b1' },
    ]);

    expect(trail).toEqual([
      {
        type: 'boundary-timer-armed',
        step: 'a',
        token: 't1',
        exception: 'b1',
        exceptionName: 'b1',
        ...NO_TIME,
        timeDuration: 'PT1H',
      },
      {
        type: 'boundary-triggered',
        step: 'a',
        name: 'a',
        exception: 'b1',
        exceptionName: 'b1',
        interrupting: false,
        cancelledActivities: [],
        cancelledItems: 0,
        occurrence: null,
      },
    ]);
  });

  it('recusa a resposta com um acontecimento fora do formato', () => {
    const broken = [
      { ...armed, step: '' },
      { ...armed, token: undefined },
      { ...armed, exception: 1 },
      { type: 'boundary-timer-carried', step: 'a', token: 't1' },
      { type: 'boundary-timer-carried', step: 'a', exception: 'b1' },
      { type: 'boundary-timer-carried', token: 't1', exception: 'b1' },
      { ...triggered, step: undefined },
      { ...triggered, exception: '' },
    ];

    for (const effect of broken) {
      expect(toTrail([effect])).toBeNull();
    }
  });
});

describe('relógios de borda da etapa aberta', () => {
  const step = { token: 't1', step: 'a', kind: 'task', state: 'pending' };

  function openStepsWith(boundaryTimers: unknown) {
    return toSimulationResult({
      status: 'running',
      applied: 0,
      open: [{ ...step, boundaryTimers }],
    })?.open;
  }

  it('lê o relógio com o tempo já calculado', () => {
    const [open] =
      openStepsWith([
        {
          id: 'b1',
          name: 'Avisar',
          interrupting: true,
          timeDate: '2026-12-26T12:00:00Z',
        },
        { id: 'b2', timeCycle: 'R/PT1H', occurrence: 4 },
      ]) ?? [];

    expect(open?.boundaryTimers).toEqual([
      {
        id: 'b1',
        name: 'Avisar',
        interrupting: true,
        ...NO_TIME,
        timeDate: '2026-12-26T12:00:00Z',
      },
      {
        id: 'b2',
        name: 'b2',
        interrupting: false,
        ...NO_TIME,
        timeCycle: 'R/PT1H',
        occurrence: 4,
      },
    ]);
  });

  it('vale vazio quando o serviço não manda, e recusa o relógio sem id', () => {
    expect(openStepsWith(undefined)?.[0]?.boundaryTimers).toEqual([]);
    expect(openStepsWith([{ name: 'Avisar' }])).toBeUndefined();
    expect(toOpenBoundaryTimer('b1')).toBeNull();
  });
});
