import { describe, expect, it, vi } from 'vitest';

import { main } from './check-pr.mjs';

const PR = {
  title: 'chore(workspace): [GH-21] add the issue forms',
  body: 'Closes #21',
  labels: [{ name: 'Tooling' }, { name: 'area:tooling' }],
  milestone: { title: '01 Quadro e cartões' },
  assignees: [{ login: 'mateusmacedo' }],
};

function fakeDeps(pr) {
  const output = { log: [], error: [], summary: [] };
  return {
    output,
    deps: {
      github: { gh: vi.fn(() => JSON.stringify(pr)) },
      lintHeader: vi.fn(() => []),
      log: (text) => output.log.push(text),
      error: (text) => output.error.push(text),
      summary: (text) => output.summary.push(text),
    },
  };
}

describe('check-pr', () => {
  it('aprova o PR completo', () => {
    const { deps, output } = fakeDeps(PR);
    expect(main(['--pr', '22'], deps)).toBe(0);
    expect(deps.github.gh).toHaveBeenCalledWith([
      'pr',
      'view',
      '22',
      '-R',
      'mateusmacedo/process-platform',
      '--json',
      'title,body,labels,milestone,assignees,author',
    ]);
    expect(output.log[0]).toBe('PR #22: segue a rule github-tracking.');
  });

  it('reprova e lista o que falta, também no resumo do job', () => {
    const { deps, output } = fakeDeps({
      ...PR,
      labels: [],
      milestone: null,
      assignees: [],
    });
    expect(main(['--pr', '22'], deps)).toBe(1);
    expect(output.error[0]).toContain(
      'O PR #22 não segue a rule github-tracking',
    );
    expect(output.error[0]).toContain('falta a milestone da entrega');
    expect(output.summary[0]).toBe(output.error[0]);
  });

  it('deixa de fora o PR aberto por bot', () => {
    const { deps, output } = fakeDeps({
      ...PR,
      title: 'chore(deps): update dependency x to v2',
      labels: [],
      author: { login: 'app/renovate', is_bot: true },
    });
    expect(main(['--pr', '30'], deps)).toBe(0);
    expect(deps.lintHeader).not.toHaveBeenCalled();
    expect(output.log[0]).toBe(
      'PR #30 é do bot app/renovate: fica fora da rule.',
    );
  });

  it('exige o número do PR', () => {
    const { deps, output } = fakeDeps(PR);
    expect(main([], deps)).toBe(2);
    expect(output.error[0]).toContain('Uso:');
  });
});
