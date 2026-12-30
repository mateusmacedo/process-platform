import {
  activateReporter,
  CLIENT_EVENTS_ROUTE,
  type ClientEventReporter,
  createClientEventReporter,
  MAX_EVENTS_PER_REPORT,
  MAX_EVENTS_PER_TAB,
  REPEAT_INTERVAL_MS,
  RETRY_DELAY_MS,
  reportRequestFailure,
  reportScreenError,
  reportScriptError,
  SEND_DELAY_MS,
} from './client-events';

interface SentReport {
  readonly appVersion: string;
  readonly workspaceId?: string;
  readonly events: readonly Record<string, unknown>[];
}

const BOARDS_FAILURE = {
  method: 'GET',
  url: '/panel-api/v1/workspaces/ws-1/boards',
  reason: 'network',
  durationMs: 4,
} as const;

const answered = async () => new Response(null, { status: 204 });

function stubFetch(answer: () => Promise<Response> = answered) {
  const fetchMock = vi.fn((_url: string, _init: RequestInit) => answer());
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function sentReports(fetchMock: ReturnType<typeof stubFetch>): SentReport[] {
  return fetchMock.mock.calls.map(([, init]) => JSON.parse(String(init.body)));
}

function sentEvents(fetchMock: ReturnType<typeof stubFetch>) {
  return sentReports(fetchMock).flatMap((report) => report.events);
}

function startReporter(workspaceId?: string): ClientEventReporter {
  const reporter = createClientEventReporter({
    appVersion: '1.4.0',
    screenRoute: () => '/quadro',
    workspaceId: () => workspaceId,
  });
  deactivate = activateReporter(reporter);
  return reporter;
}

function errorNamed(name: string): Error {
  return Object.assign(new Error('senha do banco: hunter2'), { name });
}

/** O relato espera quem o ligue; o que um teste deixou à espera não passa para o seguinte. */
function forgetHeldEvents(): void {
  startReporter();
  deactivate();
}

let deactivate: () => void = () => undefined;

describe('relato do navegador', () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] });
  });

  afterEach(() => {
    deactivate();
    forgetHeldEvents();
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('envia o erro de tela sem a mensagem nem a pilha', async () => {
    const fetchMock = stubFetch();
    startReporter('ws-1');

    reportScreenError(
      Object.assign(new TypeError('Ana não tem saldo'), {
        digest: '1234@E394',
      }),
    );
    await vi.advanceTimersByTimeAsync(SEND_DELAY_MS);

    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe(CLIENT_EVENTS_ROUTE);
    expect(init).toMatchObject({ method: 'POST', keepalive: true });
    expect(sentReports(fetchMock)).toEqual([
      {
        appVersion: '1.4.0',
        workspaceId: 'ws-1',
        events: [
          {
            kind: 'screen_error',
            route: '/quadro',
            errorName: 'TypeError',
            digest: '1234@E394',
          },
        ],
      },
    ]);
  });

  it.each([
    ['um texto', 'falhou'],
    ['nada', null],
    ['um erro com o nome fora do formato', errorNamed('não achei a Ana')],
    ['um erro sem nome', { digest: 'com espaço no meio' }],
  ])('relata %s como erro sem nome', async (_caso, error) => {
    const fetchMock = stubFetch();
    startReporter();

    reportScriptError(error);
    await vi.advanceTimersByTimeAsync(SEND_DELAY_MS);

    expect(sentReports(fetchMock)).toEqual([
      {
        appVersion: '1.4.0',
        events: [
          {
            kind: 'script_error',
            route: '/quadro',
            errorName: 'UnknownError',
          },
        ],
      },
    ]);
  });

  it('relata o pedido sem resposta pelo modelo da rota, com a duração no limite do contrato', async () => {
    const fetchMock = stubFetch();
    startReporter();

    reportRequestFailure({
      method: 'GET',
      url: '/panel-api/v1/workspaces/ws-1/boards?q=Ana',
      reason: 'timeout',
      durationMs: 7_200_000,
    });
    await vi.advanceTimersByTimeAsync(SEND_DELAY_MS);

    expect(sentEvents(fetchMock)).toEqual([
      {
        kind: 'request_failed',
        route: '/quadro',
        method: 'GET',
        apiRoute: '/panel-api/v1/workspaces/{id}/boards',
        reason: 'timeout',
        durationMs: 600_000,
      },
    ]);
  });

  it('relata o mesmo erro uma vez por minuto', async () => {
    const fetchMock = stubFetch();
    startReporter();

    reportScreenError(errorNamed('TypeError'));
    reportScreenError(errorNamed('TypeError'));
    reportScreenError(errorNamed('RangeError'));
    await vi.advanceTimersByTimeAsync(REPEAT_INTERVAL_MS);
    reportScreenError(errorNamed('TypeError'));
    await vi.advanceTimersByTimeAsync(SEND_DELAY_MS);

    expect(sentEvents(fetchMock).map((event) => event.errorName)).toEqual([
      'TypeError',
      'RangeError',
      'TypeError',
    ]);
  });

  it('divide o envio e para no limite da aba', async () => {
    const fetchMock = stubFetch();
    startReporter();

    for (let index = 0; index < MAX_EVENTS_PER_TAB + 5; index += 1) {
      reportScriptError(errorNamed(`Error${index}`));
    }
    await vi.advanceTimersByTimeAsync(3 * SEND_DELAY_MS);

    expect(sentReports(fetchMock).map(({ events }) => events.length)).toEqual([
      MAX_EVENTS_PER_REPORT,
      MAX_EVENTS_PER_REPORT,
    ]);
  });

  it('guarda o que não saiu e tenta de novo mais tarde', async () => {
    let online = false;
    const fetchMock = stubFetch(async () => {
      if (!online) {
        throw new TypeError('Failed to fetch');
      }
      return answered();
    });
    startReporter();

    reportScreenError(errorNamed('TypeError'));
    await vi.advanceTimersByTimeAsync(SEND_DELAY_MS);
    online = true;
    await vi.advanceTimersByTimeAsync(2 * RETRY_DELAY_MS);

    expect(sentEvents(fetchMock).map((event) => event.errorName)).toEqual([
      'TypeError',
      'TypeError',
    ]);
  });

  it('desiste depois de cinco envios sem resposta', async () => {
    const fetchMock = stubFetch(async () => {
      throw new TypeError('Failed to fetch');
    });
    startReporter();

    reportScreenError(errorNamed('TypeError'));
    await vi.advanceTimersByTimeAsync(20 * RETRY_DELAY_MS);

    expect(fetchMock).toHaveBeenCalledTimes(5);
  });

  it('na saída da página, envia o erro que espera e descarta o pedido interrompido', async () => {
    const fetchMock = stubFetch();
    const reporter = startReporter();

    reportScreenError(errorNamed('TypeError'));
    reportRequestFailure({
      method: 'GET',
      url: '/auth/session',
      reason: 'network',
      durationMs: 3,
    });
    reporter.leave();

    expect(sentEvents(fetchMock)).toEqual([
      { kind: 'screen_error', route: '/quadro', errorName: 'TypeError' },
    ]);
  });

  it('relata o pedido que falhou antes de o relato ser ligado', async () => {
    const fetchMock = stubFetch();
    window.history.replaceState(null, '', '/quadro');

    reportRequestFailure(BOARDS_FAILURE);
    startReporter('ws-1');
    await vi.advanceTimersByTimeAsync(SEND_DELAY_MS);

    expect(sentEvents(fetchMock)).toEqual([
      expect.objectContaining({
        kind: 'request_failed',
        apiRoute: '/panel-api/v1/workspaces/{id}/boards',
      }),
    ]);
  });

  it('não leva para a tela seguinte a falha que ninguém relatou na anterior', async () => {
    const fetchMock = stubFetch();
    window.history.replaceState(null, '', '/entrar');
    reportRequestFailure(BOARDS_FAILURE);

    window.history.replaceState(null, '', '/quadro');
    startReporter('ws-1');
    await vi.advanceTimersByTimeAsync(SEND_DELAY_MS);

    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('guarda até dez falhas à espera do relato', async () => {
    const fetchMock = stubFetch();
    window.history.replaceState(null, '', '/quadro');

    for (let index = 0; index < MAX_EVENTS_PER_REPORT + 5; index += 1) {
      reportScriptError(errorNamed(`Early${index}Error`));
    }
    startReporter();
    await vi.advanceTimersByTimeAsync(SEND_DELAY_MS * 3);

    expect(sentEvents(fetchMock)).toHaveLength(MAX_EVENTS_PER_REPORT);
  });

  it('não relata nada desligado', async () => {
    const fetchMock = stubFetch();
    const reporter = startReporter();
    deactivate();

    reportScreenError(errorNamed('TypeError'));
    reportScriptError(errorNamed('TypeError'));
    reportRequestFailure({
      method: 'GET',
      url: '/auth/session',
      reason: 'network',
      durationMs: 3,
    });
    reporter.report({
      kind: 'script_error',
      route: '/quadro',
      errorName: 'TypeError',
    });
    await vi.advanceTimersByTimeAsync(RETRY_DELAY_MS);

    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('desligar um relato antigo não desliga o que veio depois', async () => {
    const fetchMock = stubFetch();
    startReporter();
    const deactivateFirst = deactivate;
    startReporter();
    deactivateFirst();

    reportScreenError(errorNamed('TypeError'));
    await vi.advanceTimersByTimeAsync(SEND_DELAY_MS);

    expect(sentEvents(fetchMock)).toHaveLength(1);
  });

  it('o erro ocorrido num espaço sai com ele, mesmo que a troca venha antes do envio', async () => {
    const fetchMock = stubFetch();
    let workspaceId = 'ws-a';
    const reporter = createClientEventReporter({
      appVersion: '1.4.0',
      screenRoute: () => '/quadro',
      workspaceId: () => workspaceId,
    });
    deactivate = activateReporter(reporter);

    reportScreenError(errorNamed('TypeError'));
    workspaceId = 'ws-b';
    reportScreenError(errorNamed('RangeError'));
    await vi.advanceTimersByTimeAsync(SEND_DELAY_MS * 3);

    const spaces = sentReports(fetchMock).flatMap((report) =>
      report.events.map((event) => [event.errorName, report.workspaceId]),
    );
    expect(spaces.sort()).toEqual([
      ['RangeError', 'ws-b'],
      ['TypeError', 'ws-a'],
    ]);
  });
});
