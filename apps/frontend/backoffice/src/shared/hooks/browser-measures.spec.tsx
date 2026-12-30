import { fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';

import {
  activateReporter,
  type ClientEvent,
  type ClientEventReporter,
  createClientEventReporter,
  SEND_DELAY_MS,
} from '@/shared/api/client-events';

import { useAbandonReport } from './use-abandon-report';
import { markNavigationStart, useScreenReady } from './use-screen-ready';

interface FormProps {
  readonly outcome?: 'succeeded' | 'failed';
}

function Form({ outcome }: Readonly<FormProps>) {
  const [name, setName] = useState('');
  const tracking = useAbandonReport({ action: 'create_role', value: name });
  return (
    <>
      <input
        aria-label="Nome"
        value={name}
        onChange={(event) => setName(event.target.value)}
      />
      <button type="button" onClick={() => outcome && tracking[outcome]()}>
        Enviar
      </button>
      <button
        type="button"
        onClick={() => {
          tracking.close();
          setName('');
        }}
      >
        Cancelar
      </button>
    </>
  );
}

function Screen({ pending }: Readonly<{ pending: boolean }>) {
  useScreenReady(pending);
  return null;
}

let events: ClientEvent[] = [];
let deactivate: () => void = () => undefined;

function typeName(text: string) {
  fireEvent.change(screen.getByRole('textbox', { name: 'Nome' }), {
    target: { value: text },
  });
}

function send() {
  fireEvent.click(screen.getByRole('button', { name: 'Enviar' }));
}

describe('medidas das telas e das ações', () => {
  beforeEach(() => {
    events = [];
    const reporter: ClientEventReporter = {
      report: (event) => events.push(event),
      screenRoute: () => '/quadro',
      leave: () => undefined,
      stop: () => undefined,
    };
    deactivate = activateReporter(reporter);
  });

  afterEach(() => deactivate());

  it('conta o formulário mexido e fechado, sem o texto digitado', () => {
    const view = render(<Form />);
    typeName('segredo');

    view.unmount();

    expect(events).toEqual([
      {
        kind: 'action_abandoned',
        route: '/quadro',
        action: 'create_role',
        reason: 'closed',
        durationMs: expect.any(Number),
      },
    ]);
    expect(JSON.stringify(events)).not.toContain('segredo');
  });

  it('não conta o formulário intocado, desfeito ou concluído', () => {
    render(<Form />).unmount();
    const reverted = render(<Form />);
    typeName('a');
    typeName('');
    reverted.unmount();
    const done = render(<Form outcome="succeeded" />);
    typeName('a');
    send();
    done.unmount();

    expect(events).toEqual([]);
  });

  it('diz que a tentativa falhou quando fecha depois da recusa', () => {
    const view = render(<Form outcome="failed" />);
    typeName('a');
    send();

    view.unmount();

    expect(events).toMatchObject([{ reason: 'failed' }]);
  });

  it('diz que a pessoa navegou quando o caminho mudou', () => {
    const view = render(<Form />);
    typeName('a');
    window.history.pushState({}, '', '/outra');

    view.unmount();
    window.history.pushState({}, '', '/');

    expect(events).toMatchObject([{ reason: 'navigated' }]);
  });

  it('conta o formulário que fecha sem desmontar, uma vez', () => {
    const view = render(<Form />);
    typeName('a');

    fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
    view.unmount();

    expect(events).toMatchObject([{ reason: 'closed' }]);
    expect(events).toHaveLength(1);
  });

  it('relata a tela pronta uma vez, quando os dados chegam', () => {
    markNavigationStart();
    const view = render(<Screen pending />);
    expect(events).toEqual([]);

    view.rerender(<Screen pending={false} />);
    view.rerender(<Screen pending />);
    view.rerender(<Screen pending={false} />);

    expect(events).toEqual([
      {
        kind: 'screen_ready',
        route: '/quadro',
        durationMs: expect.any(Number),
      },
    ]);
  });

  it('conta a saída da página antes de o relato sair', async () => {
    deactivate();
    const fetchMock = vi.fn(async () => new Response(null, { status: 204 }));
    vi.stubGlobal('fetch', fetchMock);
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
    const reporter = createClientEventReporter({
      appVersion: '1',
      screenRoute: () => '/quadro',
      workspaceId: () => undefined,
    });
    deactivate = activateReporter(reporter);
    render(<Form />);
    typeName('a');

    reporter.leave();
    await vi.advanceTimersByTimeAsync(SEND_DELAY_MS);

    const calls = fetchMock.mock.calls as unknown as [string, RequestInit][];
    expect(String(calls[0]?.[1].body)).toContain('"reason":"unloaded"');
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('não descarta a medida igual à anterior', async () => {
    const fetchMock = vi.fn(async (_u: string, _i: RequestInit) => {
      return new Response(null, { status: 204 });
    });
    vi.stubGlobal('fetch', fetchMock);
    const reporter = createClientEventReporter({
      appVersion: '1',
      screenRoute: () => '/quadro',
      workspaceId: () => undefined,
    });
    const same: ClientEvent = {
      kind: 'screen_ready',
      route: '/quadro',
      durationMs: 1,
    };

    reporter.report(same);
    reporter.report(same);
    reporter.stop();

    const body = JSON.parse(String(fetchMock.mock.calls[0]?.[1].body));
    expect(body.events).toHaveLength(2);
    vi.unstubAllGlobals();
  });
});
