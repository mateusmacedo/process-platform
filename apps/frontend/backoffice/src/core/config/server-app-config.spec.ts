// @vitest-environment node
import { AppStage } from './app-config';
import { requestAppConfig } from './server-app-config';

const server = vi.hoisted(() => ({ connection: vi.fn(async () => undefined) }));

vi.mock('next/server', () => ({ connection: server.connection }));

describe('requestAppConfig', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
  });

  it('lê o ambiente do servidor na hora do pedido, e não no build', async () => {
    server.connection.mockImplementationOnce(async () => {
      vi.stubEnv('APP_NAME', 'Painel do Cliente');
      vi.stubEnv('APP_STAGE', 'prod');
    });

    await expect(requestAppConfig()).resolves.toMatchObject({
      appName: 'Painel do Cliente',
      appStage: AppStage.Prod,
    });
  });
});
