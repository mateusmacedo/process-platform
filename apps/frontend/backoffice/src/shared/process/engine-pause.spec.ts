import { advance } from './engine';
import { ACTED_AT, act, begin, tokenAt } from './engine-test-kit';
import { linearPlan } from './engine-test-plans';
import { parseRun } from './run';

const LATER = '2026-11-26T12:00:00.000Z';

describe('advance com pause e resume', () => {
  it('pausa, registra quem e quando, e recusa o avanço até a retomada', () => {
    const run = begin(linearPlan);

    const paused = act({
      plan: linearPlan,
      run,
      action: { kind: 'pause', note: ' Aguardando orçamento. ' },
      by: 'Ana',
    });
    const token = tokenAt({ run: paused, stepRef: 'a' });
    const blocked = advance({
      plan: linearPlan,
      run: paused,
      action: { kind: 'complete', tokenId: token.id },
      at: LATER,
    });

    expect(paused.pausedAt).toBe(ACTED_AT);
    expect(paused.status).toBe('running');
    expect(paused.log.at(-1)).toEqual({
      at: ACTED_AT,
      kind: 'paused',
      label: 'Processo pausado',
      note: 'Aguardando orçamento.',
      by: 'Ana',
    });
    expect(blocked).toEqual({
      ok: false,
      refusal: {
        code: 'paused',
        message: 'O processo está pausado: retome para continuar.',
      },
    });
  });

  it('retoma de onde parou e volta a aceitar o avanço', () => {
    const paused = act({
      plan: linearPlan,
      run: begin(linearPlan),
      action: { kind: 'pause' },
    });

    const resumed = act({
      plan: linearPlan,
      run: paused,
      action: { kind: 'resume' },
      at: LATER,
      by: 'Bruno',
    });
    const token = tokenAt({ run: resumed, stepRef: 'a' });
    const next = act({
      plan: linearPlan,
      run: resumed,
      action: { kind: 'complete', tokenId: token.id },
    });

    expect(resumed.pausedAt).toBeUndefined();
    expect(resumed.log.at(-1)).toEqual({
      at: LATER,
      kind: 'resumed',
      label: 'Processo retomado',
      by: 'Bruno',
    });
    expect(next.tokens.map((item) => item.stepRef)).toEqual(['b']);
  });

  it('não muda nada ao pausar o que já está pausado ou retomar o que não está', () => {
    const run = begin(linearPlan);
    const paused = act({ plan: linearPlan, run, action: { kind: 'pause' } });

    expect(act({ plan: linearPlan, run, action: { kind: 'resume' } })).toBe(
      run,
    );
    expect(
      act({ plan: linearPlan, run: paused, action: { kind: 'pause' } }),
    ).toBe(paused);
  });

  it('cancela a execução pausada e tira a pausa', () => {
    const paused = act({
      plan: linearPlan,
      run: begin(linearPlan),
      action: { kind: 'pause' },
    });

    const cancelled = act({
      plan: linearPlan,
      run: paused,
      action: { kind: 'cancel' },
    });

    expect(cancelled.status).toBe('cancelled');
    expect(cancelled.pausedAt).toBeUndefined();
  });

  it('lê a pausa gravada só na execução em andamento', () => {
    const paused = act({
      plan: linearPlan,
      run: begin(linearPlan),
      action: { kind: 'pause' },
    });
    const stored = JSON.parse(JSON.stringify(paused)) as Record<
      string,
      unknown
    >;

    expect(parseRun(stored)?.pausedAt).toBe(ACTED_AT);
    expect(
      parseRun({ ...stored, status: 'cancelled' })?.pausedAt,
    ).toBeUndefined();
    expect(
      parseRun({ ...stored, pausedAt: 'ontem' })?.pausedAt,
    ).toBeUndefined();
  });
});
