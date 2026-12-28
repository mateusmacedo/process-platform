// @vitest-environment node
import { onRequestError, register } from './instrumentation';

const server = vi.hoisted(() => ({
  prepareServer: vi.fn(),
  logRequestError: vi.fn(),
}));

vi.mock('./instrumentation-node', () => ({
  prepareServer: server.prepareServer,
}));
vi.mock('@/core/log/request-error', () => ({
  logRequestError: server.logRequestError,
}));

const FAILURE: Parameters<typeof onRequestError> = [
  new Error('falhou'),
  { path: '/quadro', method: 'GET', headers: {} },
  {
    routerKind: 'App Router',
    routePath: '/(painel)/quadro/page',
    routeType: 'render',
    renderSource: 'react-server-components',
    revalidateReason: undefined,
  },
];

describe.each([
  ['nodejs', 1],
  ['edge', 0],
])('no runtime %s', (runtime, times) => {
  beforeEach(() => {
    vi.stubEnv('NEXT_RUNTIME', runtime);
  });

  afterEach(() => {
    vi.unstubAllEnvs();
    vi.clearAllMocks();
  });

  it(`prepara o servidor ${times} vez na partida`, async () => {
    await register();

    expect(server.prepareServer).toHaveBeenCalledTimes(times);
  });

  it(`registra ${times} vez o pedido que falhou`, async () => {
    await onRequestError(...FAILURE);

    expect(server.logRequestError).toHaveBeenCalledTimes(times);
    if (times > 0) {
      expect(server.logRequestError).toHaveBeenCalledWith(...FAILURE);
    }
  });
});
