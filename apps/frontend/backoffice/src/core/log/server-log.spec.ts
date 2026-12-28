// @vitest-environment node
import { writeServerLog } from './server-log';
import { captureServerLog } from './server-log-test-kit';

describe('writeServerLog', () => {
  it('escreve uma linha em JSON com a hora, o nível e a mensagem', () => {
    const log = captureServerLog();

    writeServerLog('warn', { message: 'Algo incomum', route: '/quadro' });

    expect(log.lines()).toEqual([
      {
        time: expect.stringMatching(/^\d{4}-\d{2}-\d{2}T[\d:.]+Z$/),
        level: 'warn',
        message: 'Algo incomum',
        route: '/quadro',
      },
    ]);
  });

  it('diz qual versão do painel escreveu a linha', () => {
    vi.stubEnv('APP_VERSION', 'sha-abc1234');
    onTestFinished(() => {
      vi.unstubAllEnvs();
    });
    const log = captureServerLog();

    writeServerLog('info', { message: 'Pedido atendido' });

    expect(log.lines()[0]).toMatchObject({ version: 'sha-abc1234' });
  });

  it('mantém numa linha só o texto que traz quebra de linha', () => {
    const log = captureServerLog();

    writeServerLog('error', { message: 'primeira\nsegunda' });

    expect(log.text().trimEnd()).not.toContain('\n');
    expect(log.lines()[0]).toMatchObject({ message: 'primeira\nsegunda' });
  });
});
