import { describe, expect, it, vi } from 'vitest';

import { commentBody, MARKER, main } from './check-issue.mjs';

const COMPLETE = {
  id: 'I_21',
  issueType: { name: 'Task' },
  milestone: { title: '01 Quadro e cartões' },
  labels: { nodes: [{ name: 'Tooling' }, { name: 'area:tooling' }] },
  assignees: { nodes: [{ login: 'mateusmacedo' }] },
  comments: { nodes: [{ id: 'C_outro', body: 'Comentário de alguém' }] },
};

function fakeDeps(issue) {
  const output = { log: [], error: [], summary: [] };
  const github = {
    readIssue: vi.fn(() => issue),
    addComment: vi.fn(),
    updateComment: vi.fn(),
  };
  return {
    output,
    github,
    deps: {
      github,
      log: (text) => output.log.push(text),
      error: (text) => output.error.push(text),
      summary: (text) => output.summary.push(text),
    },
  };
}

describe('commentBody', () => {
  it('começa pelo marcador e lista o que falta', () => {
    expect(commentBody([])).toBe(`${MARKER}\n**Regras da issue**: tudo certo.`);
    expect(commentBody(['falta x'])).toContain('- falta x');
  });
});

describe('check-issue', () => {
  it('não comenta na issue completa sem comentário anterior', () => {
    const { deps, github, output } = fakeDeps(COMPLETE);
    expect(main(['--issue', '21'], deps)).toBe(0);
    expect(github.readIssue).toHaveBeenCalledWith(21);
    expect(github.addComment).not.toHaveBeenCalled();
    expect(github.updateComment).not.toHaveBeenCalled();
    expect(output.log[0]).toBe('Issue #21: segue a rule github-tracking.');
  });

  it('cria o comentário com o que falta', () => {
    const { deps, github, output } = fakeDeps({
      ...COMPLETE,
      issueType: null,
      milestone: null,
    });
    expect(main(['--issue', '21'], deps)).toBe(0);
    const [subjectId, body] = github.addComment.mock.calls[0];
    expect(subjectId).toBe('I_21');
    expect(body).toContain('falta a milestone da entrega');
    expect(body).toContain('falta o issue type');
    expect(output.summary[0]).toContain('Issue #21: falta ajustar');
  });

  it('atualiza o comentário existente, inclusive quando tudo ficou certo', () => {
    const { deps, github } = fakeDeps({
      ...COMPLETE,
      comments: {
        nodes: [{ id: 'C_regras', body: `${MARKER}\nfalta x` }],
      },
    });
    expect(main(['--issue', '21'], deps)).toBe(0);
    expect(github.updateComment).toHaveBeenCalledWith(
      'C_regras',
      expect.stringContaining('tudo certo'),
    );
    expect(github.addComment).not.toHaveBeenCalled();
  });

  it('deixa de fora a resposta da pesquisa, sem comentar na issue', () => {
    const { deps, github, output } = fakeDeps({
      ...COMPLETE,
      issueType: null,
      milestone: null,
      labels: { nodes: [{ name: 'survey' }] },
      assignees: { nodes: [] },
      comments: { nodes: [{ id: 'C_regras', body: `${MARKER}\nfalta x` }] },
    });
    expect(main(['--issue', '30'], deps)).toBe(0);
    expect(github.addComment).not.toHaveBeenCalled();
    expect(github.updateComment).not.toHaveBeenCalled();
    expect(output.log[0]).toBe(
      'Issue #30: tem a label survey (resposta da pesquisa de experiência) e fica fora da rule github-tracking.',
    );
    expect(output.summary).toEqual(output.log);
  });

  it('exige o número da issue', () => {
    const { deps, output } = fakeDeps(COMPLETE);
    expect(main(['--issue', 'x'], deps)).toBe(2);
    expect(output.error[0]).toContain('Uso:');
  });
});
