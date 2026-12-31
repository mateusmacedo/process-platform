import {
  type ClientEvent,
  createClientEventReporter,
  MAX_EVENTS_PER_TAB,
  SEND_DELAY_MS,
} from './client-events';

const VERIFIED = {
  kind: 'simulation_verified',
  route: '/processos',
  durationMs: 42_000,
  boundary: 'matched',
  origin: 'assisted',
} as const;

const REPEATED = MAX_EVENTS_PER_TAB + 5;
const ENOUGH_SENDS = 20;

function stubFetch() {
  const fetchMock = vi.fn(
    async (_url: string, _init: RequestInit) =>
      new Response(null, { status: 204 }),
  );
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function reporterOf() {
  return createClientEventReporter({
    appVersion: '1.4.0',
    screenRoute: () => '/processos',
    workspaceId: () => undefined,
  });
}

describe('verification measure of a rule', () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] });
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('conta cada verificação como medida, sem descartar a repetida e sem gastar a cota dos erros', async () => {
    const fetchMock = stubFetch();
    const reporter = reporterOf();

    for (let index = 0; index < REPEATED; index += 1) {
      reporter.report(VERIFIED as unknown as ClientEvent);
    }
    await vi.advanceTimersByTimeAsync(SEND_DELAY_MS * ENOUGH_SENDS);

    const sent = fetchMock.mock.calls.flatMap(
      ([, init]) => JSON.parse(String(init.body)).events,
    );
    expect(sent).toHaveLength(REPEATED);
    expect(sent[0]).toEqual(VERIFIED);
    reporter.stop();
  });
});
