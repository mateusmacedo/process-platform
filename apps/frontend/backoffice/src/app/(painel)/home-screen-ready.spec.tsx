import { render } from '@testing-library/react';

import HomePage from '@/app/(painel)/page';
import {
  activateReporter,
  type ClientEvent,
  type ClientEventReporter,
} from '@/shared/api/client-events';

describe('tela pronta no início', () => {
  it('relata a tela pronta uma vez', () => {
    const events: ClientEvent[] = [];
    const reporter: ClientEventReporter = {
      report: (event) => events.push(event),
      screenRoute: () => '/',
      leave: () => undefined,
      stop: () => undefined,
    };
    const deactivate = activateReporter(reporter);

    render(<HomePage />);
    deactivate();

    expect(events).toEqual([
      { kind: 'screen_ready', route: '/', durationMs: expect.any(Number) },
    ]);
  });
});
