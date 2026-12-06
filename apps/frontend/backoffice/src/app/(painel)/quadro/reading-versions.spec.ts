import {
  bumpReadings,
  changedReadings,
  FIRST_READINGS,
  trackReadings,
} from './reading-versions';
import type { BoardIntent, IntentOutcome } from './store/board-intents';
import { type BoardCommandSnapshot, SAVED } from './store/board-store';

const DONE: IntentOutcome = { kind: 'done' };
const COMMENT: BoardIntent = { kind: 'add-comment', cardId: 'x', text: 'Oi' };

describe('changedReadings', () => {
  it('marca o histórico e a leitura do tipo da intenção aceita', () => {
    expect(changedReadings({ intent: COMMENT, outcome: DONE })).toEqual([
      'activity',
      'comments',
    ]);
    expect(
      changedReadings({
        intent: { kind: 'restore-card', cardId: 'x' },
        outcome: DONE,
      }),
    ).toEqual(['activity', 'archive']);
  });

  it('marca só o histórico da intenção sem leitura própria', () => {
    expect(
      changedReadings({
        intent: { kind: 'due-done', cardId: 'x', done: true },
        outcome: DONE,
      }),
    ).toEqual(['activity']);
  });

  it('não marca nada na recusa', () => {
    expect(
      changedReadings({
        intent: COMMENT,
        outcome: { kind: 'refused', message: 'Não.' },
      }),
    ).toEqual([]);
  });
});

describe('bumpReadings', () => {
  it('soma um a cada leitura marcada e devolve as mesmas versões sem marca', () => {
    const bumped = bumpReadings({
      versions: FIRST_READINGS,
      kinds: ['comments', 'activity'],
    });

    expect(bumped).toEqual({ ...FIRST_READINGS, comments: 1, activity: 1 });
    expect(bumpReadings({ versions: bumped, kinds: [] })).toBe(bumped);
  });
});

describe('trackReadings', () => {
  const snapshot = (): BoardCommandSnapshot => ({ board: null, status: SAVED });

  it('avisa as leituras velhas depois da resposta e devolve o desfecho', async () => {
    const onChanged = vi.fn();
    const tracked = trackReadings({
      store: { snapshot, send: () => Promise.resolve(DONE) },
      onChanged,
    });

    const outcome = await tracked.send(COMMENT);

    expect(outcome).toBe(DONE);
    expect(onChanged).toHaveBeenCalledWith(['activity', 'comments']);
    expect(tracked.snapshot).toBe(snapshot);
  });

  it('não avisa nada na recusa', async () => {
    const onChanged = vi.fn();
    const tracked = trackReadings({
      store: {
        snapshot,
        send: () => Promise.resolve({ kind: 'refused', message: 'Não.' }),
      },
      onChanged,
    });

    await tracked.send(COMMENT);

    expect(onChanged).not.toHaveBeenCalled();
  });
});
