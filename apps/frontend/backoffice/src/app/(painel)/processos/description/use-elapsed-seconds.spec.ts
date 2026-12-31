import { act, renderHook } from '@testing-library/react';

import { useElapsedSeconds } from './use-elapsed-seconds';

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] });
});

afterEach(() => {
  vi.useRealTimers();
});

function counting(running: boolean) {
  return renderHook((active: boolean) => useElapsedSeconds(active), {
    initialProps: running,
  });
}

async function pass(milliseconds: number) {
  await act(async () => {
    await vi.advanceTimersByTimeAsync(milliseconds);
  });
}

describe('useElapsedSeconds', () => {
  it('não conta enquanto está desligado', async () => {
    const { result } = counting(false);

    await pass(3_000);

    expect(result.current).toBe(0);
  });

  it('conta os segundos, para ao desligar e recomeça do zero', async () => {
    const { result, rerender } = counting(true);
    await pass(3_000);
    const running = result.current;

    rerender(false);
    await pass(3_000);
    const stopped = result.current;
    rerender(true);

    expect(running).toBe(3);
    expect(stopped).toBe(3);
    expect(result.current).toBe(0);
  });
});
