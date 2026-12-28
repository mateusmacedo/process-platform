// @vitest-environment node
import { captureServerLog } from '@/core/log/server-log-test-kit';

import { prepareServer } from './instrumentation-node';

const nextConsole = vi.hoisted(() => ({ structureConsole: vi.fn() }));

const requestLog = vi.hoisted(() => ({ logRequests: vi.fn() }));

vi.mock('@/core/log/next-console', () => nextConsole);
vi.mock('@/core/log/request-log', () => requestLog);

function stubExit() {
  const exit = vi.spyOn(process, 'exit').mockReturnValue(undefined as never);
  onTestFinished(() => exit.mockRestore());
  return exit;
}

describe('prepareServer', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    nextConsole.structureConsole.mockClear();
    requestLog.logRequests.mockClear();
  });

  it('deixa subir com a configuração válida', () => {
    const exit = stubExit();
    const log = captureServerLog();
    vi.stubEnv('APP_STAGE', 'homolog');

    prepareServer();

    expect(exit).not.toHaveBeenCalled();
    expect(log.lines()).toEqual([]);
  });

  it('encerra o processo com o motivo no log quando o ambiente é inválido', () => {
    const exit = stubExit();
    const log = captureServerLog();
    vi.stubEnv('APP_STAGE', 'producao');

    prepareServer();

    expect(exit).toHaveBeenCalledExactlyOnceWith(1);
    expect(log.lines()).toEqual([
      expect.objectContaining({
        level: 'error',
        message: 'O painel não subiu: configuração inválida',
        reason: expect.stringContaining('APP_STAGE inválido: "producao"'),
      }),
    ]);
  });

  it.each([
    ['production', 1],
    ['development', 0],
  ])(
    'em %s, estrutura o console e registra os pedidos %i vez',
    (nodeEnv, times) => {
      vi.stubEnv('NODE_ENV', nodeEnv);

      prepareServer();

      expect(nextConsole.structureConsole).toHaveBeenCalledTimes(times);
      expect(requestLog.logRequests).toHaveBeenCalledTimes(times);
    },
  );
});
