import { isMoment, momentText } from './iso-time';
import {
  cycleText,
  fitsFields,
  flowTimerText,
  newTimerDefinition,
  readableTime,
  readCycleFields,
  startingTime,
  timerText,
  timerTime,
  withTimerTime,
  writeCycle,
} from './timer-definition';

const START = '2026-01-05T09:00';
const END = '2026-01-31T18:00';

describe('timerTime', () => {
  it('diz qual dos três tempos a definição tem', () => {
    expect(timerTime({ timeDate: START })).toEqual({
      kind: 'date',
      text: START,
    });
    expect(timerTime({ timeDuration: 'P2D' })).toEqual({
      kind: 'duration',
      text: 'P2D',
    });
    expect(timerTime({ timeCycle: 'R/PT1H' })).toEqual({
      kind: 'cycle',
      text: 'R/PT1H',
    });
  });

  it('não acha tempo na definição vazia', () => {
    expect(timerTime({ timeDate: null })).toBeUndefined();
  });
});

describe('withTimerTime', () => {
  it('troca o tempo e tira os outros, sem tocar no resto', () => {
    const documentation = [{ text: 'Avisa o gerente' }];
    expect(
      withTimerTime(
        {
          id: 'd1',
          type: 'timer',
          timeDuration: 'P2D',
          timeCycle: 'R/PT1H',
          documentation,
        },
        { kind: 'date', text: START },
      ),
    ).toEqual({ id: 'd1', type: 'timer', timeDate: START, documentation });
  });
});

describe('readCycleFields', () => {
  it.each([
    ['R/PT1H', { every: { amount: 1, unit: 'hours' } }],
    ['R5/P1D', { every: { amount: 1, unit: 'days' }, times: 5 }],
  ] as const)('lê %s e grava o mesmo texto', (text, fields) => {
    expect(readCycleFields(text)).toEqual(fields);
    expect(writeCycle(fields)).toBe(text);
  });

  it.each([
    `R/${START}/P7D`,
    `R3/P1D/${END}`,
    'R/P1M',
    'R0/P1D',
    'PT1H',
    'etapas.pedido.ciclo',
  ])('não aproxima "%s"', (text) => {
    expect(readCycleFields(text)).toBeNull();
  });
});

describe('cycleText', () => {
  it('diz o intervalo, o total de vezes, o início e o fim', () => {
    expect(cycleText('R/PT1H')).toBe('a cada 1 hora');
    expect(cycleText('R5/P1D')).toBe('a cada 1 dia, 5 vezes');
    expect(cycleText('R1/P1D')).toBe('a cada 1 dia, 1 vez');
    expect(cycleText(`R/${START}/P7D`)).toBe(
      `a cada 7 dias, a partir de ${momentText(START)}`,
    );
    expect(cycleText(`R3/P1D/${END}`)).toBe(
      `a cada 1 dia, 3 vezes, até ${momentText(END)}`,
    );
    expect(cycleText(`R3/${START}/${END}`)).toBe(
      `de ${momentText(START)} a ${momentText(END)}, e no mesmo intervalo, 3 vezes`,
    );
  });

  it.each(['PT1H', 'R/amanhã', 'R/PT1H/amanhã', `R/${START}/amanhã`])(
    'recusa "%s"',
    (text) => {
      expect(cycleText(text)).toBeNull();
    },
  );
});

describe('fitsFields', () => {
  it.each([
    ['duration', 'P2D', true],
    ['duration', 'P1DT2H', false],
    ['duration', 'etapas.pedido.prazo', false],
    ['date', START, true],
    ['date', '2026-01-05', false],
    ['cycle', 'R3/PT1H', true],
    ['cycle', `R3/PT1H/${END}`, false],
  ] as const)('%s "%s": %s', (kind, text, fits) => {
    expect(fitsFields({ kind, text })).toBe(fits);
  });
});

describe('startingTime', () => {
  it('começa cada jeito com um tempo que os campos mostram', () => {
    expect(startingTime('duration')).toEqual({
      kind: 'duration',
      text: 'PT1H',
    });
    expect(startingTime('cycle')).toEqual({ kind: 'cycle', text: 'R/PT1H' });
    expect(isMoment(startingTime('date').text)).toBe(true);
    expect(newTimerDefinition('d')).toEqual({
      id: 'd',
      type: 'timer',
      timeDuration: 'PT1H',
    });
  });
});

describe('readableTime', () => {
  it('lê o ISO 8601 e devolve nulo na expressão', () => {
    expect(readableTime({ kind: 'duration', text: 'P1DT2H' })).toBe(
      'após 1 dia e 2 horas',
    );
    expect(readableTime({ kind: 'cycle', text: 'R/PT1H' })).toBe(
      'a cada 1 hora',
    );
    expect(
      readableTime({ kind: 'date', text: 'etapas.pedido.data' }),
    ).toBeNull();
  });
});

describe('timerText', () => {
  it('resume cada tempo', () => {
    expect(timerText({ timeDuration: 'P2D' })).toBe('após 2 dias');
    expect(timerText({ timeDate: START })).toBe(`em ${momentText(START)}`);
    expect(timerText({ timeCycle: 'R3/PT1H' })).toBe('a cada 1 hora, 3 vezes');
  });

  it('mostra a expressão como foi escrita', () => {
    expect(timerText({ timeDuration: 'etapas.pedido.prazo' })).toBe(
      'após etapas.pedido.prazo',
    );
    expect(timerText({ timeDate: 'etapas.pedido.data' })).toBe(
      'em etapas.pedido.data',
    );
    expect(timerText({ timeCycle: 'etapas.pedido.ciclo' })).toBe(
      'a cada etapas.pedido.ciclo',
    );
  });

  it('diz que falta o tempo', () => {
    expect(timerText({})).toBe('sem tempo escolhido');
    expect(timerText({ timeDuration: ' ' })).toBe('sem tempo escolhido');
  });
});

describe('flowTimerText', () => {
  it('diz o que a espera do fluxo aguarda', () => {
    expect(flowTimerText({ timeDuration: 'P2D' })).toBe('Espera 2 dias');
    expect(flowTimerText({ timeDate: START })).toBe(`Até ${momentText(START)}`);
    expect(flowTimerText({ timeCycle: 'R3/PT1H' })).toBe(
      'Espera a próxima vez: a cada 1 hora, 3 vezes',
    );
  });

  it('mostra a expressão como foi escrita', () => {
    expect(flowTimerText({ timeDuration: 'etapas.pedido.prazo' })).toBe(
      'Espera etapas.pedido.prazo',
    );
    expect(flowTimerText({ timeDate: 'etapas.pedido.data' })).toBe(
      'Até etapas.pedido.data',
    );
  });

  it('não diz nada enquanto o tempo não foi escolhido', () => {
    expect(flowTimerText({})).toBe('');
    expect(flowTimerText({ timeDuration: ' ' })).toBe('');
  });
});
