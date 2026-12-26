import { nextStart, nextStartText, type StartTimer } from './next-start';

const ACTIVATED = new Date('2026-03-02T12:00:00Z');

interface NextParams {
  readonly timer: StartTimer;
  readonly now?: string;
}

function next({ timer, now }: NextParams): string {
  const result = nextStart({
    timer,
    activatedAt: ACTIVATED,
    now: now === undefined ? ACTIVATED : new Date(now),
  });
  return result.kind === 'at' ? result.at.toISOString() : result.kind;
}

describe('próxima vez de um Início por tempo', () => {
  it('lê a data no fuso do desenho, em UTC sem ele, ou com o deslocamento escrito', () => {
    const timeDate = '2026-03-05T09:00';

    expect(next({ timer: { timeDate, timeZone: 'America/Sao_Paulo' } })).toBe(
      '2026-03-05T12:00:00.000Z',
    );
    expect(next({ timer: { timeDate } })).toBe('2026-03-05T09:00:00.000Z');
    expect(next({ timer: { timeDate: `${timeDate}+02:00` } })).toBe(
      '2026-03-05T07:00:00.000Z',
    );
  });

  it('a data que passou não ocorre de novo', () => {
    expect(next({ timer: { timeDate: '2026-01-05T09:00Z' } })).toBe('over');
  });

  it('a repetição sem a primeira vez conta da ativação, até o total', () => {
    const timer = { timeCycle: 'R2/PT1H' };

    expect(next({ timer })).toBe('2026-03-02T13:00:00.000Z');
    expect(next({ timer, now: '2026-03-02T13:00:00Z' })).toBe(
      '2026-03-02T14:00:00.000Z',
    );
    expect(next({ timer, now: '2026-03-02T14:00:00Z' })).toBe('over');
  });

  it('a repetição mantém o horário do lugar quando o relógio muda', () => {
    const timer = {
      timeCycle: 'R/2026-03-07T09:00/P1D',
      timeZone: 'America/New_York',
    };

    expect(next({ timer })).toBe('2026-03-07T14:00:00.000Z');
    expect(next({ timer, now: '2026-03-07T14:00:00Z' })).toBe(
      '2026-03-08T13:00:00.000Z',
    );
  });

  it('o horário que o relógio pula avança, e o que ele repete vale na primeira passagem', () => {
    const timeZone = 'America/New_York';

    expect(next({ timer: { timeDate: '2026-03-08T02:30', timeZone } })).toBe(
      '2026-03-08T07:30:00.000Z',
    );
    expect(next({ timer: { timeDate: '2026-11-01T01:30', timeZone } })).toBe(
      '2026-11-01T05:30:00.000Z',
    );
    expect(next({ timer: { timeDate: '2026-11-01T09:00', timeZone } })).toBe(
      '2026-11-01T14:00:00.000Z',
    );
  });

  it('a mensal do dia 31 vai ao último dia do mês curto e volta ao 31', () => {
    const timer = { timeCycle: 'R/2026-01-31T09:00/P1M' };

    expect(next({ timer })).toBe('2026-03-31T09:00:00.000Z');
    expect(next({ timer, now: '2026-04-01T00:00:00Z' })).toBe(
      '2026-04-30T09:00:00.000Z',
    );
    expect(next({ timer, now: '2026-05-01T00:00:00Z' })).toBe(
      '2026-05-31T09:00:00.000Z',
    );
  });

  it('a repetição que acabou antes da ativação não ocorre', () => {
    expect(next({ timer: { timeCycle: 'R2/2026-01-05T09:00/P1D' } })).toBe(
      'over',
    );
  });

  it.each([
    [{}],
    [{ timeDate: 'prazo' }],
    [{ timeCycle: 'R/prazo' }],
    [{ timeCycle: 'R/ontem/P1D' }],
    [{ timeCycle: 'R/PT1S' }],
    [{ timeCycle: 'R3/P1D/2026-01-31T18:00' }],
    [{ timeDate: '2026-03-05T09:00', timeZone: 'Marte/Olympus' }],
  ])('não inventa a próxima vez de %o', (timer) => {
    expect(next({ timer })).toBe('unknown');
  });

  it('sem saber quando o vínculo foi ativado, não conta a repetição dali', () => {
    const activatedAt = new Date('');

    expect(
      nextStart({
        timer: { timeCycle: 'R/P1D' },
        activatedAt,
        now: ACTIVATED,
      }),
    ).toEqual({ kind: 'unknown' });
  });

  it('diz a próxima vez no fuso do desenho, ou por que não há', () => {
    const said = (timer: StartTimer) =>
      nextStartText({ timer, activatedAt: ACTIVATED, now: ACTIVATED });

    expect(
      said({ timeDate: '2026-03-05T09:00', timeZone: 'America/Sao_Paulo' }),
    ).toBe('próxima vez prevista em 05/03/2026 às 09:00 (America/Sao_Paulo)');
    expect(said({ timeDate: '2026-03-05T09:00' })).toContain('09:00 (UTC)');
    expect(said({ timeDate: '2026-01-05T09:00' })).toMatch(/^não há próxima/);
    expect(said({ timeDate: 'prazo' })).toMatch(/calculada pelo serviço/);
  });
});
