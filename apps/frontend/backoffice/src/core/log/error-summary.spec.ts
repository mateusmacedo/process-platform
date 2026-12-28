// @vitest-environment node
import { summaryOf } from './error-summary';

const FAKE_TOKEN = 'eyJhbGciOiJub25lIn0.token-falso';

describe('summaryOf', () => {
  it('diz o nome e o lugar do erro, sem o texto dele', () => {
    const summary = summaryOf(new TypeError(`cookie bo_access=${FAKE_TOKEN}`));

    expect(summary.errorName).toBe('TypeError');
    expect(summary.stack).toMatch(/^at .*error-summary\.spec\.ts/);
    expect(JSON.stringify(summary)).not.toContain(FAKE_TOKEN);
  });

  it('leva o código que a tela mostra à pessoa', () => {
    const error = Object.assign(new Error('falhou'), { digest: '123456' });

    expect(summaryOf(error).digest).toBe('123456');
  });

  it.each([
    ['do Node', { code: 'ECONNREFUSED' }, 'ECONNREFUSED'],
    ['do Next', { __NEXT_ERROR_CODE: 'E394' }, 'E394'],
  ])('leva o código %s', (_origin, fields, errorCode) => {
    const error = Object.assign(new Error('falhou'), fields);

    expect(summaryOf(error).errorCode).toBe(errorCode);
  });

  it.each([42, FAKE_TOKEN, ''])(
    'não leva o código fora do formato: %j',
    (code) => {
      const error = Object.assign(new Error('falhou'), { code });

      expect(summaryOf(error).errorCode).toBeUndefined();
    },
  );

  it('limita os quadros da pilha', () => {
    const frames = Array.from({ length: 40 }, (_, line) => `    at f:${line}`);
    const error = new Error('falhou');
    error.stack = ['Error: falhou', ...frames].join('\n');

    expect(summaryOf(error).stack?.split('\n')).toHaveLength(12);
  });

  it('aceita o erro sem pilha', () => {
    const error = new Error('falhou');
    error.stack = undefined;

    expect(summaryOf(error).stack).toBe('');
  });

  it('não repete o que foi lançado sem ser um erro', () => {
    expect(summaryOf(FAKE_TOKEN)).toEqual({ errorName: 'desconhecido' });
  });
});
