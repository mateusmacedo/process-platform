import { fakeRun } from '@/shared/api/run-api-fake';

import { cardBehindRun } from './use-card-reread';

describe('cardBehindRun', () => {
  it('vê o início pendente de uma execução que o run já conhece', () => {
    expect(
      cardBehindRun({
        reserved: { runId: 'run-1', startPending: true },
        run: fakeRun(),
      }),
    ).toBe(true);
  });

  it('vê a reserva de uma execução encerrada', () => {
    expect(
      cardBehindRun({
        reserved: { runId: 'run-1', startPending: false },
        run: fakeRun({ lifecycle: 'closed' }),
      }),
    ).toBe(true);
  });

  it('não vê atraso sem reserva, sem execução, em outra execução ou com a execução em curso', () => {
    const reserved = { runId: 'run-1', startPending: false };

    expect(cardBehindRun({ reserved: undefined, run: fakeRun() })).toBe(false);
    expect(cardBehindRun({ reserved, run: null })).toBe(false);
    expect(
      cardBehindRun({
        reserved: { runId: 'run-9', startPending: true },
        run: fakeRun(),
      }),
    ).toBe(false);
    expect(cardBehindRun({ reserved, run: fakeRun() })).toBe(false);
  });
});
