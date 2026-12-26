import {
  browserTimeZone,
  fitsStartFields,
  readStartCycle,
  startingStartTime,
  startTime,
  startTimer,
  timeZoneOptions,
  writeStartCycle,
} from './start-timer';

const DAILY = { amount: 1, unit: 'days' } as const;

function browserIn(timeZone: string) {
  vi.spyOn(Intl.DateTimeFormat.prototype, 'resolvedOptions').mockReturnValue({
    timeZone,
  } as Intl.ResolvedDateTimeFormatOptions);
}

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

describe('repetição do Início nos campos', () => {
  it.each([
    ['R/P1D', { every: DAILY }],
    ['R3/PT2H', { every: { amount: 2, unit: 'hours' }, times: 3 }],
    ['R/2027-01-31T09:00/P1D', { first: '2027-01-31T09:00', every: DAILY }],
    [
      'R12/2027-01-31T09:00/P1M',
      { first: '2027-01-31T09:00', every: 'month', times: 12 },
    ],
  ] as const)('lê e grava %s sem mudar nada', (text, cycle) => {
    const read = readStartCycle(text);

    expect(read).toEqual(cycle);
    expect(read === null ? null : writeStartCycle(read)).toBe(text);
  });

  it.each([
    ['zero vezes', 'R0/P1D'],
    ['o fim escrito', 'R/P1D/2027-01-31T09:00'],
    ['um deslocamento', 'R/2027-01-31T09:00-03:00/P1D'],
    ['um intervalo de duas unidades', 'R/P1DT2H'],
    ['uma expressão', '"R/P1D"'],
  ])('não põe nos campos a repetição com %s', (_, text) => {
    expect(readStartCycle(text)).toBeNull();
  });
});

describe('tempo do Início', () => {
  it('conta a duração, que o Início não aceita, como falta', () => {
    const timer = { id: 't', type: 'timer' } as const;

    expect(startTime({ ...timer, timeDuration: 'P1D' })).toBeUndefined();
    expect(startTime(timer)).toBeUndefined();
    expect(startTime({ ...timer, timeCycle: 'R/P1D' })).toEqual({
      kind: 'cycle',
      text: 'R/P1D',
    });
  });

  it('só põe nos campos a data sem deslocamento, que o fuso escolhido lê', () => {
    const fits = (text: string) => fitsStartFields({ kind: 'date', text });

    expect(fits('2027-01-31T18:00')).toBe(true);
    expect(fits('2027-01-31T18:00-03:00')).toBe(false);
    expect(fits('hoje')).toBe(false);
    expect(fitsStartFields({ kind: 'cycle', text: 'R/P1D' })).toBe(true);
    expect(fitsStartFields({ kind: 'cycle', text: 'R/P1Y' })).toBe(false);
  });

  it('nasce amanhã às 09:00, uma vez ou todos os dias, no fuso do navegador', () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 11, 31, 15, 30));
    browserIn('America/Sao_Paulo');

    expect(startingStartTime('date').text).toBe('2027-01-01T09:00');
    expect(startTimer({ id: 't', time: startingStartTime('cycle') })).toEqual({
      id: 't',
      type: 'timer',
      timeCycle: 'R/2027-01-01T09:00/P1D',
      timeZone: 'America/Sao_Paulo',
    });
  });
});

describe('fusos', () => {
  it('usa o UTC quando o navegador não diz o fuso', () => {
    browserIn('');

    expect(browserTimeZone()).toBe('UTC');
  });

  it('oferece o UTC, os do navegador e o que o documento já traz', () => {
    const known = timeZoneOptions('UTC');

    expect(known).toContain('UTC');
    expect(known).toContain('America/Sao_Paulo');
    expect(timeZoneOptions('Marte/Olympus')).toEqual([
      'Marte/Olympus',
      ...known,
    ]);
  });
});
