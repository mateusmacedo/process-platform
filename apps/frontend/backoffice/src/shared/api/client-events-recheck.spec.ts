import {
  type ClientEvent,
  createClientEventReporter,
  MAX_EVENTS_PER_TAB,
  SEND_DELAY_MS,
} from './client-events';

const BLOCKED = {
  kind: 'recheck_blocked',
  route: '/processos/tarefas',
  stage: 'complete',
  reason: 'task_changed',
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

describe('aviso de releitura barrada no relato', () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] });
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('conta cada barrada como medida, sem descartar a repetida e sem gastar a cota dos erros', async () => {
    const fetchMock = stubFetch();
    const reporter = createClientEventReporter({
      appVersion: '1.4.0',
      screenRoute: () => '/processos/tarefas',
      workspaceId: () => undefined,
    });

    for (let index = 0; index < REPEATED; index += 1) {
      reporter.report(BLOCKED as unknown as ClientEvent);
    }
    await vi.advanceTimersByTimeAsync(SEND_DELAY_MS * ENOUGH_SENDS);

    const sent = fetchMock.mock.calls.flatMap(
      ([, init]) => JSON.parse(String(init.body)).events,
    );
    expect(sent).toHaveLength(REPEATED);
    expect(sent[0]).toEqual(BLOCKED);
    reporter.stop();
  });
});
