import type {
  BoundaryTimerArmedEffect,
  BoundaryTriggeredEffect,
} from '@/shared/api/process-simulation-boundary-contract';
import type { SimulationEffect } from '@/shared/api/process-simulation-contract';

import { EMPTY_DECLARATIONS } from './model/declarations';
import { trailLines } from './simulation-trail-text';

const OPENED: SimulationEffect = {
  type: 'step-opened',
  step: 'aprovar',
  token: 't1',
  kind: 'approval',
  name: 'Aprovar compra',
  waiting: 'person',
};

const ARMED: BoundaryTimerArmedEffect = {
  type: 'boundary-timer-armed',
  step: 'aprovar',
  token: 't1',
  exception: 'b1',
  exceptionName: 'Avisar o gerente',
  timeDate: null,
  timeDuration: 'P2D',
  timeCycle: null,
  occurrence: null,
};

const TRIGGERED: BoundaryTriggeredEffect = {
  type: 'boundary-triggered',
  step: 'aprovar',
  name: 'Aprovar compra',
  exception: 'b1',
  exceptionName: 'Avisar o gerente',
  interrupting: false,
  cancelledActivities: [],
  cancelledItems: 0,
  occurrence: null,
};

function lastLine(...trail: SimulationEffect[]) {
  const line = trailLines({ trail, declarations: EMPTY_DECLARATIONS }).at(-1);
  return { text: line?.text, details: line?.details };
}

describe('trilha do evento de borda de tempo', () => {
  it('diz quando o tempo começou a contar, com o nome da etapa', () => {
    expect(lastLine(OPENED, ARMED).text).toBe(
      'Aprovar compra: o tempo do evento de borda Avisar o gerente começou a contar, após 2 dias.',
    );
  });

  it('diz a ocorrência que a repetição espera', () => {
    const cycle = {
      ...ARMED,
      timeDuration: null,
      timeCycle: 'R3/P1D',
      occurrence: 2,
    };

    expect(lastLine(OPENED, cycle).text).toBe(
      'Aprovar compra: o tempo do evento de borda Avisar o gerente começou a contar, a cada 1 dia, 3 vezes, ocorrência 2.',
    );
  });

  it('diz que o tempo segue contando na etapa reaberta', () => {
    const carried = {
      type: 'boundary-timer-carried',
      step: 'aprovar',
      token: 't2',
      exception: 'b1',
    } as const;

    expect(lastLine(OPENED, ARMED, carried).text).toBe(
      'Aprovar compra: o tempo do evento de borda Avisar o gerente segue contando, sem recomeçar.',
    );
    expect(lastLine(carried).text).toBe(
      'aprovar: o tempo do evento de borda b1 segue contando, sem recomeçar.',
    );
  });

  it('diz o disparo que deixa a atividade seguir, com a ocorrência', () => {
    expect(lastLine({ ...TRIGGERED, occurrence: 2 })).toEqual({
      text: 'Aprovar compra: evento de borda Avisar o gerente disparado pelo tempo, ocorrência 2; a atividade continua.',
      details: [],
    });
  });

  it('diz o que o disparo que interrompe cancelou', () => {
    expect(
      lastLine({
        ...TRIGGERED,
        interrupting: true,
        cancelledActivities: ['a1'],
        cancelledItems: 3,
      }),
    ).toEqual({
      text: 'Aprovar compra: evento de borda Avisar o gerente disparado pelo tempo; interrompe a atividade.',
      details: [
        'A atividade em curso foi cancelada, e o efeito dela pode ter ocorrido.',
        '3 itens do "para cada" foram cancelados.',
      ],
    });
  });
});
