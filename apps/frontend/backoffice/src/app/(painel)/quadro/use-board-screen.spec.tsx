import { render, screen, waitFor } from '@testing-library/react';
import { renderToString } from 'react-dom/server';

import type { BoardCommandStore } from './store/board-store';
import { setupStore } from './store/command-store-test-kit';
import { useBoard } from './use-board';
import { useBoardFeedback } from './use-board-feedback';
import { useBoardScreen } from './use-board-screen';

interface ProbeProps {
  readonly store: BoardCommandStore;
}

function Probe({ store }: Readonly<ProbeProps>) {
  const feedback = useBoardFeedback();
  const state = useBoard({ store });
  const { today } = useBoardScreen({ state, feedback });
  return <output>{today ?? 'sem relógio'}</output>;
}

// NOTE: só o relógio é simulado, ao meio-dia local, para o dia não depender do fuso de quem roda o teste.
function setClockToLocalNoon() {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date(2026, 10, 26, 12));
}

describe('useBoardScreen', () => {
  afterEach(() => vi.useRealTimers());

  it('não tem o dia de hoje na renderização do servidor', () => {
    const { store } = setupStore();

    expect(renderToString(<Probe store={store} />)).toContain('sem relógio');
  });

  it('tem o dia de hoje depois de montar no navegador', async () => {
    setClockToLocalNoon();
    const { store } = setupStore();

    render(<Probe store={store} />);

    await waitFor(() =>
      expect(screen.getByRole('status').textContent).toBe('2026-11-26'),
    );
  });
});
