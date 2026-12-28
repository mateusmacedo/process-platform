// @vitest-environment node
import {
  markAsLogged,
  type ServerConsole,
  structureConsole,
} from './next-console';
import { captureServerLog } from './server-log-test-kit';

const FAKE_TOKEN = 'eyJhbGciOiJub25lIn0.token-falso';

function structuredConsole(): ServerConsole {
  const once = vi.spyOn(process, 'once').mockReturnThis();
  onTestFinished(() => once.mockRestore());
  const target: ServerConsole = {
    debug: vi.fn(),
    error: vi.fn(),
    info: vi.fn(),
    log: vi.fn(),
    warn: vi.fn(),
  };
  structureConsole(target);
  return target;
}

/** O que o código deixou para quando o processo encerrar. */
function exitHook(): () => void {
  const once = vi.mocked(process.once);
  const call = once.mock.calls.find(([event]) => String(event) === 'exit');
  return call?.[1] as () => void;
}

describe('structureConsole', () => {
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it.each([
    ['debug', 'info'],
    ['info', 'info'],
    ['log', 'info'],
    ['warn', 'warn'],
    ['error', 'error'],
  ] as const)('leva o console.%s ao log no nível %s', (method, level) => {
    const log = captureServerLog();

    structuredConsole()[method]('Texto', 'do Next');

    expect(log.lines()).toEqual([
      expect.objectContaining({ level, message: 'Texto do Next' }),
    ]);
  });

  it('tira do texto a cor do terminal e a query dos endereços', () => {
    const log = captureServerLog();

    structuredConsole().error(
      `\u001b[31m⨯\u001b[39m Failed to handle request for /quadro?token=${FAKE_TOKEN} agora`,
    );

    expect(log.lines()[0]).toMatchObject({
      message: '⨯ Failed to handle request for /quadro agora',
    });
  });

  it('não escreve linha vazia', () => {
    const log = captureServerLog();

    structuredConsole().log('', { qualquer: 'coisa' });

    expect(log.lines()).toEqual([]);
  });

  it('registra uma vez só o erro que o Next repete, sem o texto dele', () => {
    const log = captureServerLog();
    const target = structuredConsole();
    const error = new TypeError(`falhou com ${FAKE_TOKEN}`);

    target.error(error);
    target.error('⨯', error);
    vi.runAllTimers();
    target.error(error);
    vi.runAllTimers();

    expect(log.lines()).toEqual([
      expect.objectContaining({
        level: 'error',
        message: 'Erro registrado pelo servidor do Next',
        errorName: 'TypeError',
      }),
    ]);
    expect(log.text()).not.toContain(FAKE_TOKEN);
  });

  it('deixa a linha do pedido valer quando ela sai antes do prazo', () => {
    const log = captureServerLog();
    const error = new Error('falhou');

    structuredConsole().error(error);
    markAsLogged(error);
    vi.runAllTimers();

    expect(log.lines()).toEqual([]);
  });

  it('não perde o erro que ainda esperava quando o processo encerra', () => {
    const log = captureServerLog();
    const target = structuredConsole();

    target.error(new RangeError('falhou'));
    exitHook()();
    vi.runAllTimers();

    expect(log.lines()).toEqual([
      expect.objectContaining({ errorName: 'RangeError' }),
    ]);
  });
});

describe('markAsLogged', () => {
  it('ignora o que foi lançado sem ser um erro', () => {
    expect(() => markAsLogged('texto')).not.toThrow();
  });
});
