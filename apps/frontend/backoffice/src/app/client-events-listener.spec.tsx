import { render } from '@testing-library/react';

import { CLIENT_EVENTS_ROUTE } from '@/shared/api/client-events';

import { ClientEventsListener } from './client-events-listener';
import { ErrorScreen } from './error-screen';

function stubFetch() {
  const fetchMock = vi.fn(
    async (_url: string, _init: RequestInit) =>
      new Response(null, { status: 204 }),
  );
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function leavePage(): void {
  window.dispatchEvent(new Event('pagehide'));
}

function rejectionOf(reason: unknown): Event {
  return Object.assign(new Event('unhandledrejection'), { reason });
}

/**
 * Quem ainda escuta os erros da aba depois de a tela sair.
 *
 * WHY: o Vitest reprova a rodada quando um evento `error` acontece sem ninguém escutando.
 */
function listenToErrors() {
  const heard = vi.fn();
  window.addEventListener('error', heard);
  onTestFinished(() => window.removeEventListener('error', heard));
  return heard;
}

function reportsSentTo(fetchMock: ReturnType<typeof stubFetch>) {
  return fetchMock.mock.calls
    .filter(([url]) => url === CLIENT_EVENTS_ROUTE)
    .map(([, init]) => JSON.parse(String(init.body)));
}

describe('ClientEventsListener', () => {
  afterEach(() => {
    window.history.replaceState(null, '', '/');
    vi.unstubAllGlobals();
  });

  it('sem ter conhecido a versão nesta aba, relata como desconhecida', () => {
    const fetchMock = stubFetch();
    render(<ClientEventsListener />);

    window.dispatchEvent(rejectionOf(new TypeError()));
    leavePage();

    expect(reportsSentTo(fetchMock)).toEqual([
      expect.objectContaining({ appVersion: 'unknown' }),
    ]);
  });

  it('sem receber a versão, relata a última que a aba conheceu', () => {
    const fetchMock = stubFetch();
    const { unmount } = render(<ClientEventsListener appVersion="1.4.0" />);
    unmount();
    render(<ClientEventsListener />);

    window.dispatchEvent(rejectionOf(new TypeError()));
    leavePage();

    expect(reportsSentTo(fetchMock)).toEqual([
      expect.objectContaining({ appVersion: '1.4.0' }),
    ]);
  });

  it('relata o erro de script e a promessa rejeitada, com a rota e o workspace de agora', () => {
    const fetchMock = stubFetch();
    const { rerender } = render(<ClientEventsListener appVersion="1.4.0" />);
    rerender(<ClientEventsListener appVersion="1.4.0" workspaceId="ws-1" />);
    window.history.replaceState(null, '', '/quadro?card=QD-12');

    window.dispatchEvent(new ErrorEvent('error', { error: new RangeError() }));
    window.dispatchEvent(rejectionOf(new TypeError()));
    leavePage();

    expect(reportsSentTo(fetchMock)).toEqual([
      {
        appVersion: '1.4.0',
        workspaceId: 'ws-1',
        events: [
          { kind: 'script_error', route: '/quadro', errorName: 'RangeError' },
          { kind: 'script_error', route: '/quadro', errorName: 'TypeError' },
        ],
      },
    ]);
  });

  it('ignora o evento sem o objeto do erro', () => {
    const fetchMock = stubFetch();
    render(<ClientEventsListener />);

    window.dispatchEvent(new ErrorEvent('error', { message: 'Script error.' }));
    leavePage();

    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('relata a tela que quebrou, com a rota de fora da lista escondida', () => {
    const fetchMock = stubFetch();
    window.history.replaceState(null, '', '/ana/saldo');

    render(
      <>
        <ClientEventsListener appVersion="1.4.0" />
        <ErrorScreen error={new TypeError('hunter2')} retry={vi.fn()} />
      </>,
    );
    leavePage();

    expect(reportsSentTo(fetchMock)).toEqual([
      {
        appVersion: '1.4.0',
        events: [
          {
            kind: 'screen_error',
            route: '/desconhecida',
            errorName: 'TypeError',
          },
        ],
      },
    ]);
  });

  it('para de escutar ao sair da tela', () => {
    const fetchMock = stubFetch();
    const heard = listenToErrors();
    const { unmount } = render(<ClientEventsListener />);
    unmount();

    window.dispatchEvent(new ErrorEvent('error', { error: new RangeError() }));
    window.dispatchEvent(rejectionOf(new TypeError()));
    leavePage();

    expect(heard).toHaveBeenCalledOnce();
    expect(fetchMock).not.toHaveBeenCalled();
  });
});
