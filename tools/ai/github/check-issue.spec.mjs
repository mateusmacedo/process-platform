import { describe, expect, it, vi } from 'vitest';

import { commentBody, MARKER, main } from './check-issue.mjs';

const COMPLETE = {
  issueType: { name: 'Task' },
  milestone: { title: '01 Quadro e cartões' },
  labels: { nodes: [{ name: 'Tooling' }, { name: 'area:tooling' }] },
  assignees: { nodes: [{ login: 'mateusmacedo' }] },
};

function fakeDeps(issue, commentIds = '') {
  const output = { log: [], error: [], summary: [] };
  const gh = vi.fn((args) => (args.includes('--jq') ? commentIds : ''));
  return {
    output,
    gh,
    deps: {
      github: {
        gh,
        graphql: vi.fn(() => ({ repository: { issue } })),
      },
      log: (text) => output.log.push(text),
      error: (text) => output.error.push(text),
      summary: (text) => output.summary.push(text),
    },
  };
}

function writes(gh) {
  return gh.mock.calls
    .filter(([args]) => args.includes('--method'))
    .map(([args, options]) => ({ args, body: JSON.parse(options.input).body }));
}

describe('commentBody', () => {
  it('começa pelo marcador e lista o que falta', () => {
    expect(commentBody([])).toBe(`${MARKER}\n**Regras da issue**: tudo certo.`);
    expect(commentBody(['falta x'])).toContain('- falta x');
  });
});

describe('check-issue', () => {
  it('não comenta na issue completa sem comentário anterior', () => {
    const { deps, gh, output } = fakeDeps(COMPLETE);
    expect(main(['--issue', '21'], deps)).toBe(0);
    expect(writes(gh)).toEqual([]);
    expect(output.log[0]).toBe('Issue #21: segue a rule github-tracking.');
  });

  it('cria o comentário com o que falta', () => {
    const { deps, gh, output } = fakeDeps({
      ...COMPLETE,
      issueType: null,
      milestone: null,
    });
    expect(main(['--issue', '21'], deps)).toBe(0);
    const [post] = writes(gh);
    expect(post.args).toEqual([
      'api',
      '--method',
      'POST',
      'repos/mateusmacedo/process-platform/issues/21/comments',
      '--input',
      '-',
    ]);
    expect(post.body).toContain('falta a milestone da entrega');
    expect(post.body).toContain('falta o issue type');
    expect(output.summary[0]).toContain('Issue #21: falta ajustar');
  });

  it('atualiza o comentário existente, inclusive quando tudo ficou certo', () => {
    const { deps, gh } = fakeDeps(COMPLETE, '991\n');
    expect(main(['--issue', '21'], deps)).toBe(0);
    const [patch] = writes(gh);
    expect(patch.args.slice(0, 4)).toEqual([
      'api',
      '--method',
      'PATCH',
      'repos/mateusmacedo/process-platform/issues/comments/991',
    ]);
    expect(patch.body).toContain('tudo certo');
  });

  it('exige o número da issue', () => {
    const { deps, output } = fakeDeps(COMPLETE);
    expect(main(['--issue', 'x'], deps)).toBe(2);
    expect(output.error[0]).toContain('Uso:');
  });
});
