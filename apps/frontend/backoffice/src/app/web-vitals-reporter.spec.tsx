import { render } from '@testing-library/react';

import { activateReporter, type ClientEvent } from '@/shared/api/client-events';

import { WebVitalsReporter } from './web-vitals-reporter';

const vitals = vi.hoisted(() => ({
  report: (_metric: { name: string; value: number }) => {},
}));

vi.mock('next/web-vitals', () => ({
  useReportWebVitals: (callback: typeof vitals.report) => {
    vitals.report = callback;
  },
}));

describe('WebVitalsReporter', () => {
  function reportedAfter(report: () => void): ClientEvent[] {
    const events: ClientEvent[] = [];
    const deactivate = activateReporter({
      report: (event) => events.push(event),
      screenRoute: () => '/quadro',
      leave: () => undefined,
      stop: () => undefined,
    });
    render(<WebVitalsReporter />);
    report();
    deactivate();
    return events;
  }

  it('relata só LCP, INP e CLS, na rota em que o documento abriu', () => {
    const events = reportedAfter(() => {
      for (const name of ['TTFB', 'FCP', 'LCP', 'INP', 'CLS']) {
        vitals.report({ name, value: 0.5 });
      }
    });

    expect(events).toEqual(
      ['LCP', 'INP', 'CLS'].map((name) => ({
        kind: 'web_vital',
        route: '/quadro',
        name,
        value: 0.5,
      })),
    );
  });

  it('limita cada medida ao maior valor que o contrato aceita', () => {
    const events = reportedAfter(() => {
      vitals.report({ name: 'LCP', value: 900_000 });
      vitals.report({ name: 'CLS', value: 900_000 });
    });

    expect(events).toMatchObject([
      { name: 'LCP', value: 600_000 },
      { name: 'CLS', value: 10 },
    ]);
  });
});
