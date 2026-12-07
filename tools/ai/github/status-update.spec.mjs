import { describe, expect, it, vi } from 'vitest';

import { createGitHub } from './gh.mjs';
import { main, validateStatusUpdate } from './status-update.mjs';

const BODY = [
  '**Em risco**: o ritmo está abaixo do cronograma.',
  '',
  '**Feito**',
  '- Entrega 00 concluída (#3, PR #18).',
  '',
  '## Próximos marcos',
  '- Entrega 01 (#4).',
  '',
  '**Riscos**:',
  '- Ritmo.',
].join('\n');

const ARGS = [
  '--status',
  'AT_RISK',
  '--start',
  '2026-12-01',
  '--target',
  '2026-12-31',
  '--body-file',
  'status.md',
];

function fakeDeps({ body = BODY, createStatusUpdate = vi.fn() } = {}) {
  const output = { log: [], error: [] };
  return {
    output,
    deps: {
      github: { createStatusUpdate },
      readFile: vi.fn(() => body),
      log: (text) => output.log.push(text),
      error: (text) => output.error.push(text),
    },
  };
}

describe('validateStatusUpdate', () => {
  it('aceita seções em título ou em negrito', () => {
    expect(
      validateStatusUpdate(
        { status: 'ON_TRACK', start: '2026-12-01', target: '2026-12-31' },
        BODY,
      ),
    ).toEqual([]);
  });

  it('acusa status, datas e corpo ausente', () => {
    expect(
      validateStatusUpdate(
        { status: 'OK', start: '2026-02-30', target: '31/12/2026' },
        '  ',
      ),
    ).toEqual([
      expect.stringContaining('--status deve ser'),
      '--start deve ser uma data AAAA-MM-DD',
      '--target deve ser uma data AAAA-MM-DD',
      'falta o corpo: --body-file com o texto do status update',
    ]);
  });

  it('acusa início depois do alvo e seção que falta', () => {
    expect(
      validateStatusUpdate(
        { status: 'COMPLETE', start: '2026-12-31', target: '2026-12-01' },
        '**Feito**\n- tudo',
      ),
    ).toEqual([
      '--start vem depois de --target',
      'o corpo não tem a seção "Próximos marcos"',
      'o corpo não tem a seção "Riscos"',
    ]);
  });
});

describe('main', () => {
  it('publica o status update com o corpo do arquivo', () => {
    const { deps, output } = fakeDeps();
    expect(main(ARGS, deps)).toBe(0);
    expect(deps.github.createStatusUpdate).toHaveBeenCalledWith({
      status: 'AT_RISK',
      startDate: '2026-12-01',
      targetDate: '2026-12-31',
      body: BODY,
    });
    expect(output.log[0]).toBe(
      'Status update publicado no Project 6: AT_RISK, de 2026-12-01 a 2026-12-31.',
    );
  });

  it('recusa sem corpo e não publica', () => {
    const { deps, output } = fakeDeps();
    expect(main(ARGS.slice(0, 6), deps)).toBe(2);
    expect(output.error[0]).toContain('falta o corpo');
    expect(deps.github.createStatusUpdate).not.toHaveBeenCalled();

    deps.readFile.mockImplementation(() => {
      throw new Error('ENOENT');
    });
    expect(main(ARGS, deps)).toBe(2);
    expect(output.error[1]).toContain(
      'não foi possível ler --body-file: ENOENT',
    );
  });

  it('no --dry-run confere sem publicar', () => {
    const { deps, output } = fakeDeps();
    expect(main([...ARGS, '--dry-run'], deps)).toBe(0);
    expect(deps.github.createStatusUpdate).not.toHaveBeenCalled();
    expect(output.log[0]).toContain('Tudo certo para publicar');
  });

  it('relata a falha do GitHub', () => {
    const { deps, output } = fakeDeps({
      createStatusUpdate: vi.fn(() => {
        throw new Error('sem escopo project');
      }),
    });
    expect(main(ARGS, deps)).toBe(1);
    expect(output.error[0]).toBe(
      'O status update não foi publicado: sem escopo project',
    );
  });

  it('mostra a ajuda e o erro de uso', () => {
    const { deps, output } = fakeDeps();
    expect(main(['--help'], deps)).toBe(0);
    expect(output.log[0]).toContain(
      'Uso: node tools/ai/github/status-update.mjs',
    );
    expect(main(['--x'], deps)).toBe(2);
  });
});

describe('createStatusUpdate', () => {
  it('manda a mutation com o ID do Project 6', () => {
    const calls = [];
    const run = (_bin, args, options) => {
      calls.push({ args, options });
      if (args[1] === 'view')
        return { status: 0, stdout: '{"id":"PROJ"}', stderr: '' };
      return {
        status: 0,
        stdout:
          '{"data":{"createProjectV2StatusUpdate":{"statusUpdate":{"id":"S","status":"ON_TRACK"}}}}',
        stderr: '',
      };
    };
    expect(
      createGitHub(run).createStatusUpdate({ status: 'ON_TRACK', body: 'b' }),
    ).toEqual({ id: 'S', status: 'ON_TRACK' });
    expect(JSON.parse(calls[1].options.input).variables.input).toEqual({
      projectId: 'PROJ',
      status: 'ON_TRACK',
      body: 'b',
    });
  });
});
