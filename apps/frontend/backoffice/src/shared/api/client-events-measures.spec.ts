import {
  type ClientEvent,
  type ClientEventReporter,
  createClientEventReporter,
  MAX_EVENTS_PER_TAB,
  SEND_DELAY_MS,
} from './client-events';

const MEASURES_PER_TAB = 60;
const BEYOND_THE_QUOTA = 70;
const ENOUGH_SENDS = 20;

interface SentEvent {
  readonly kind: string;
}

function stubFetch() {
  const fetchMock = vi.fn(
    async (_url: string, _init: RequestInit) =>
      new Response(null, { status: 204 }),
  );
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function sentBatches(
  fetchMock: ReturnType<typeof stubFetch>,
): readonly (readonly SentEvent[])[] {
  return fetchMock.mock.calls.map(
    ([, init]) => JSON.parse(String(init.body)).events,
  );
}

function sentOfKind(fetchMock: ReturnType<typeof stubFetch>, kind: string) {
  return sentBatches(fetchMock)
    .flat()
    .filter((event) => event.kind === kind);
}

function startReporter(): ClientEventReporter {
  return createClientEventReporter({
    appVersion: '1.4.0',
    screenRoute: () => '/quadro',
    workspaceId: () => undefined,
  });
}

function screenReady(index: number): ClientEvent {
  const route = `/tela-${index}`;
  const event = { kind: 'screen_ready', route, durationMs: 100 };
  return event as unknown as ClientEvent;
}

function scriptError(index: number): ClientEvent {
  const route = `/tela-${index}`;
  const event = { kind: 'script_error', route, errorName: 'TypeError' };
  return event as unknown as ClientEvent;
}

function reportMany(
  reporter: ClientEventReporter,
  eventOf: (index: number) => ClientEvent,
) {
  for (let index = 0; index < BEYOND_THE_QUOTA; index += 1) {
    reporter.report(eventOf(index));
  }
}

function waitForTheSends() {
  return vi.advanceTimersByTimeAsync(SEND_DELAY_MS * ENOUGH_SENDS);
}

describe('relato das medidas do navegador', () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] });
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('envia até 60 medidas por aba', async () => {
    const fetchMock = stubFetch();
    const reporter = startReporter();

    reportMany(reporter, screenReady);
    await waitForTheSends();

    expect(sentOfKind(fetchMock, 'screen_ready')).toHaveLength(
      MEASURES_PER_TAB,
    );
    reporter.stop();
  });

  it('as medidas não gastam a cota dos erros', async () => {
    const fetchMock = stubFetch();
    const reporter = startReporter();

    reportMany(reporter, screenReady);
    reportMany(reporter, scriptError);
    await waitForTheSends();
    await waitForTheSends();

    expect(sentOfKind(fetchMock, 'script_error')).toHaveLength(
      MAX_EVENTS_PER_TAB,
    );
    reporter.stop();
  });

  it('não mistura medida e erro no mesmo relato', async () => {
    const fetchMock = stubFetch();
    const reporter = startReporter();

    reporter.report(screenReady(1));
    reporter.report(scriptError(1));
    await waitForTheSends();

    const kinds = sentBatches(fetchMock).map((batch) =>
      batch.map((event) => event.kind),
    );
    expect(kinds).toContainEqual(['screen_ready']);
    expect(kinds).toContainEqual(['script_error']);
    reporter.stop();
  });
});
