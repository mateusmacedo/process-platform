import { describe, expect, it, vi } from 'vitest';

import { main } from './pr-type-label.mjs';

const LABELS = {
  repository: {
    labels: {
      nodes: [
        { id: 'L_bug', name: 'Bug' },
        { id: 'L_tooling', name: 'Tooling' },
      ],
    },
  },
};

function fakeDeps(pr, labels = LABELS) {
  const output = { log: [], error: [] };
  const github = {
    readPullRequest: vi.fn(() => ({ id: 'PR_30', ...pr })),
    repositoryInfo: vi.fn(() => labels),
    addLabels: vi.fn(),
  };
  return {
    output,
    github,
    deps: {
      github,
      log: (text) => output.log.push(text),
      error: (text) => output.error.push(text),
    },
  };
}

describe('pr-type-label', () => {
  it('põe a label de tipo do prefixo da branch quando o PR não tem nenhuma', () => {
    const { deps, github, output } = fakeDeps({
      labels: { nodes: [{ name: 'area:board' }] },
      headRefName: 'fix/GH-9-card-move',
    });
    expect(main(['--pr', '30'], deps)).toBe(0);
    expect(github.readPullRequest).toHaveBeenCalledWith(30);
    expect(github.addLabels).toHaveBeenCalledWith('PR_30', ['L_bug']);
    expect(output.log[0]).toContain('label de tipo Bug');
  });

  it('mantém a label de tipo que o PR já tem', () => {
    const { deps, github, output } = fakeDeps({
      labels: { nodes: [{ name: 'Tooling' }] },
      headRefName: 'chore/GH-21-x',
    });
    expect(main(['--pr', '22'], deps)).toBe(0);
    expect(github.addLabels).not.toHaveBeenCalled();
    expect(output.log[0]).toContain('já tem a label de tipo Tooling');
  });

  it('não escolhe label para branch sem prefixo de tipo', () => {
    const { deps, github, output } = fakeDeps({
      labels: { nodes: [] },
      headRefName: 'wip',
    });
    expect(main(['--pr', '22'], deps)).toBe(0);
    expect(github.addLabels).not.toHaveBeenCalled();
    expect(output.log[0]).toContain('não tem prefixo de tipo');
  });

  it('lança quando a label do prefixo não existe no repositório', () => {
    const { deps } = fakeDeps(
      { labels: { nodes: [] }, headRefName: 'test/GH-9-x' },
      { repository: { labels: { nodes: [] } } },
    );
    expect(() => main(['--pr', '22'], deps)).toThrow(
      'a label Tests não existe',
    );
  });

  it('exige o número do PR', () => {
    const { deps } = fakeDeps({ labels: { nodes: [] }, headRefName: 'wip' });
    expect(main(['--pr'], deps)).toBe(2);
  });
});
