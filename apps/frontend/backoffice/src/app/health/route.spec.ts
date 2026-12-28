// @vitest-environment node
import { GET } from './route';

const server = vi.hoisted(() => ({ connection: vi.fn(async () => undefined) }));

vi.mock('next/server', () => ({ connection: server.connection }));

describe('GET /health', () => {
  it('diz que o servidor atende, sem deixar a resposta em cache', async () => {
    const response = await GET();

    expect(response.status).toBe(200);
    expect(response.headers.get('cache-control')).toBe('no-store');
    await expect(response.json()).resolves.toEqual({ status: 'ok' });
  });

  it('é montada a cada pedido, e não no build', async () => {
    server.connection.mockClear();

    await GET();

    expect(server.connection).toHaveBeenCalledOnce();
  });
});
