// @vitest-environment node
import { createServer, get } from 'node:http';
import type { AddressInfo } from 'node:net';

import { logRequests } from './request-log';
import { captureServerLog } from './server-log-test-kit';

const MISSING_FILE = '/_next/static/chunks/antigo.js';

const server = createServer((request, response) => {
  response.statusCode = request.url === MISSING_FILE ? 404 : 200;
  response.end();
});

function ask(path: string, headers: Record<string, string> = {}) {
  const { port } = server.address() as AddressInfo;
  return new Promise<void>((resolve, reject) => {
    get({ port, path, headers }, (response) => {
      response.resume().on('end', resolve);
    }).on('error', reject);
  });
}

describe('logRequests', () => {
  beforeAll(async () => {
    logRequests();
    await new Promise<void>((resolve) => {
      server.listen(0, '127.0.0.1', resolve);
    });
  });

  afterAll(() => {
    server.close();
  });

  afterEach(() => {
    vi.unstubAllEnvs();
  });

  it('escreve uma linha por pedido, com o status, a duração e a versão que atendeu', async () => {
    vi.stubEnv('APP_VERSION', 'sha-abc1234');
    const log = captureServerLog();

    await ask('/processos/execucao?run=r-1', { 'x-request-id': 'req-7' });

    expect(log.lines()).toEqual([
      {
        time: expect.any(String),
        level: 'info',
        version: 'sha-abc1234',
        message: 'Pedido atendido',
        requestId: 'req-7',
        method: 'GET',
        route: '/processos/execucao',
        status: 200,
        durationMs: expect.any(Number),
      },
    ]);
  });

  it.each([
    '/quadro/maria.silva@exemplo.com',
    '/Quadro',
    '/01HZX',
    `/${'a'.repeat(200)}`,
  ])('não leva para o log o endereço %s, que não é do painel', async (path) => {
    const log = captureServerLog();

    await ask(path);

    expect(log.lines()).toEqual([expect.objectContaining({ route: 'outra' })]);
  });

  it.each(['/health', '/health/backoffice', '/_next/static/chunks/atual.js'])(
    'não escreve nada sobre %s atendido',
    async (path) => {
      const log = captureServerLog();

      await ask(path);

      expect(log.lines()).toEqual([]);
    },
  );

  it('escreve o arquivo estático que faltou, sem o nome dele', async () => {
    const log = captureServerLog();

    await ask(MISSING_FILE);

    expect(log.lines()).toEqual([
      expect.objectContaining({ route: '/_next/static', status: 404 }),
    ]);
    expect(log.text()).not.toContain('antigo');
  });

  it('descarta o identificador de pedido fora do formato', async () => {
    const log = captureServerLog();

    await ask('/quadro', { 'x-request-id': 'id com espaço' });

    expect(log.lines()[0]).not.toHaveProperty('requestId');
  });
});
