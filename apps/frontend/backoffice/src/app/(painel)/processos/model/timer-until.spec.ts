import { hasOffset, untilForInput, untilWithOffset } from './timer-until';

/** O navegador está a `minutesWest` minutos a oeste de Greenwich, como o `getTimezoneOffset` informa. */
function browserWest(minutesWest: number) {
  vi.spyOn(Date.prototype, 'getTimezoneOffset').mockReturnValue(minutesWest);
}

afterEach(() => {
  vi.restoreAllMocks();
});

describe('hasOffset', () => {
  it('reconhece o deslocamento em horas e minutos e o Z', () => {
    expect(hasOffset('2026-12-01T09:00-03:00')).toBe(true);
    expect(hasOffset('2026-12-01T09:00+05:30')).toBe(true);
    expect(hasOffset('2026-12-01T09:00Z')).toBe(true);
  });

  it('não vê deslocamento no horário local', () => {
    expect(hasOffset('2026-12-01T09:00')).toBe(false);
    expect(hasOffset('')).toBe(false);
  });
});

describe('untilWithOffset', () => {
  it('grava o deslocamento do navegador a oeste de Greenwich', () => {
    browserWest(180);

    expect(untilWithOffset('2026-12-01T09:00')).toBe('2026-12-01T09:00-03:00');
  });

  it('grava o deslocamento do navegador a leste, com meia hora', () => {
    browserWest(-330);

    expect(untilWithOffset('2026-12-01T09:00')).toBe('2026-12-01T09:00+05:30');
  });

  it('grava +00:00 no fuso de Greenwich', () => {
    browserWest(0);

    expect(untilWithOffset('2026-12-01T09:00')).toBe('2026-12-01T09:00+00:00');
  });

  it('deixa como está o valor que já traz deslocamento', () => {
    browserWest(180);

    expect(untilWithOffset('2026-12-01T09:00+01:00')).toBe(
      '2026-12-01T09:00+01:00',
    );
  });

  it('deixa como está o que não é um horário', () => {
    browserWest(180);

    expect(untilWithOffset('')).toBe('');
    expect(untilWithOffset('amanhã')).toBe('amanhã');
  });
});

describe('untilForInput', () => {
  it('mostra o horário local de quem grava com o mesmo deslocamento', () => {
    browserWest(180);

    expect(untilForInput('2026-12-01T09:00-03:00')).toBe('2026-12-01T09:00');
  });

  it('converte o instante gravado em outro fuso para o fuso do navegador', () => {
    browserWest(180);

    expect(untilForInput('2026-12-01T12:00+00:00')).toBe('2026-12-01T09:00');
    expect(untilForInput('2026-12-01T09:00Z')).toBe('2026-12-01T06:00');
  });

  it('muda o dia quando a conversão passa da meia-noite', () => {
    browserWest(-330);

    expect(untilForInput('2026-12-01T22:00-03:00')).toBe('2026-12-02T06:30');
  });

  it('mostra como está o horário sem deslocamento: é o local', () => {
    browserWest(180);

    expect(untilForInput('2026-12-01T09:00')).toBe('2026-12-01T09:00');
    expect(untilForInput('')).toBe('');
  });

  it('deixa como está o valor com deslocamento que não é um instante', () => {
    expect(untilForInput('2026-13-45T25:99+00:00')).toBe(
      '2026-13-45T25:99+00:00',
    );
  });
});
