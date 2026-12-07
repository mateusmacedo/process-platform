import { describe, expect, it } from 'vitest';

import {
  branchProblem,
  checkIssue,
  checkPullRequest,
  closedIssues,
  formatProblems,
  issueTypeFor,
  missingSections,
  parsePrTitle,
  typeLabelForBranch,
} from './tracking.mjs';

const COMPLETE_ISSUE = {
  labels: ['Tooling', 'area:tooling'],
  issueType: 'Task',
  milestone: '01 Quadro e cartões',
  assignees: ['mateusmacedo'],
};

const COMPLETE_PR = {
  title: 'chore(workspace): [GH-21] add the issue forms',
  body: '## Resumo\n\nCloses #21\n',
  labels: ['Tooling', 'area:tooling'],
  milestone: '01 Quadro e cartões',
  assignees: ['mateusmacedo'],
};

const noLintErrors = () => [];

describe('issueTypeFor', () => {
  it('mantém Feature e Bug e leva as demais labels de tipo para Task', () => {
    expect(issueTypeFor('Feature')).toBe('Feature');
    expect(issueTypeFor('Bug')).toBe('Bug');
    expect(issueTypeFor('Tooling')).toBe('Task');
    expect(issueTypeFor('Spike')).toBe('Task');
  });
});

describe('typeLabelForBranch', () => {
  it('traduz o prefixo da branch na label de tipo', () => {
    expect(typeLabelForBranch('feat/GH-4-board')).toBe('Feature');
    expect(typeLabelForBranch('fix/GH-9-x')).toBe('Bug');
    expect(typeLabelForBranch('perf/GH-9-x')).toBe('Improvement');
    expect(typeLabelForBranch('test/GH-9-x')).toBe('Tests');
  });

  it('não escolhe label para branch sem prefixo conhecido', () => {
    expect(typeLabelForBranch('main')).toBeNull();
    expect(typeLabelForBranch('hotfix/GH-9-x')).toBeNull();
    expect(typeLabelForBranch(undefined)).toBeNull();
  });
});

describe('missingSections', () => {
  it('aceita as três seções em nível 2 ou 3', () => {
    expect(
      missingSections('## Contexto\n\n### Escopo\n\n## Critérios de aceite\n'),
    ).toEqual([]);
  });

  it('lista as seções que faltam', () => {
    expect(missingSections('## Contexto\n')).toEqual([
      'Escopo',
      'Critérios de aceite',
    ]);
    expect(missingSections(undefined)).toHaveLength(3);
  });
});

describe('parsePrTitle', () => {
  it('separa o número da issue e o cabeçalho de commit', () => {
    expect(parsePrTitle('feat(board): [GH-4] add the board')).toEqual({
      issue: 4,
      commitHeader: 'feat(board): add the board',
    });
    expect(parsePrTitle('feat!: [GH-7] drop x')?.commitHeader).toBe(
      'feat!: drop x',
    );
  });

  it('recusa título sem a chave da issue', () => {
    expect(parsePrTitle('feat(board): add the board')).toBeNull();
    expect(parsePrTitle(undefined)).toBeNull();
  });
});

describe('closedIssues', () => {
  it('lê todos os Closes do corpo', () => {
    expect(closedIssues('Closes #3\nCloses #12')).toEqual([3, 12]);
    expect(closedIssues(null)).toEqual([]);
  });
});

describe('branchProblem', () => {
  it('aceita tipo/GH-<n>-descricao-curta', () => {
    expect(branchProblem('chore/GH-21-github-resources', 21)).toBeNull();
  });

  it('recusa branch de outra issue ou fora do padrão', () => {
    expect(branchProblem('chore/GH-20-github', 21)).toContain('GH-21');
    expect(branchProblem('feature/GH-21-x', 21)).toContain('tipos');
    expect(branchProblem('chore/GH-21-Github', 21)).not.toBeNull();
  });
});

describe('checkIssue', () => {
  it('não acusa nada na issue completa', () => {
    expect(checkIssue(COMPLETE_ISSUE)).toEqual([]);
  });

  it('acusa cada campo que falta', () => {
    expect(
      checkIssue({
        labels: [],
        issueType: null,
        milestone: null,
        assignees: [],
      }),
    ).toEqual([
      expect.stringContaining('falta a label de tipo'),
      expect.stringContaining('label de área'),
      'falta a milestone da entrega',
      'falta o responsável (assignee)',
    ]);
  });

  it('acusa mais de uma label de tipo', () => {
    expect(
      checkIssue({
        ...COMPLETE_ISSUE,
        labels: ['Chore', 'Tooling', 'area:ci'],
      }),
    ).toEqual([expect.stringContaining('mais de uma label de tipo')]);
  });

  it('acusa o issue type ausente ou diferente do que a label pede', () => {
    expect(checkIssue({ ...COMPLETE_ISSUE, issueType: null })).toEqual([
      expect.stringContaining('falta o issue type (`Task`'),
    ]);
    expect(checkIssue({ ...COMPLETE_ISSUE, issueType: 'Feature' })).toEqual([
      expect.stringContaining('pede `Task`'),
    ]);
  });
});

describe('checkPullRequest', () => {
  it('não acusa nada no PR completo', () => {
    expect(checkPullRequest(COMPLETE_PR, noLintErrors)).toEqual([]);
  });

  it('passa ao commitlint o cabeçalho sem a chave da issue', () => {
    const headers = [];
    checkPullRequest(COMPLETE_PR, (header) => {
      headers.push(header);
      return ['scope must be one of [...]'];
    });
    expect(headers).toEqual(['chore(workspace): add the issue forms']);
    expect(
      checkPullRequest(COMPLETE_PR, () => ['scope must be one of [...]']),
    ).toEqual(['o título não passa no commitlint: scope must be one of [...]']);
  });

  it('acusa título fora do formato e corpo sem Closes', () => {
    expect(
      checkPullRequest(
        { ...COMPLETE_PR, title: 'add the issue forms', body: '' },
        noLintErrors,
      ),
    ).toEqual([
      expect.stringContaining('o título não segue'),
      'o corpo não tem `Closes #<n>`',
    ]);
  });

  it('acusa Closes de outra issue', () => {
    expect(
      checkPullRequest({ ...COMPLETE_PR, body: 'Closes #4' }, noLintErrors),
    ).toEqual(['o corpo fecha #4, mas o título é da GH-21']);
  });

  it('aceita Closes de qualquer issue quando o título já está errado', () => {
    expect(
      checkPullRequest(
        { ...COMPLETE_PR, title: 'x', body: 'Closes #4' },
        noLintErrors,
      ),
    ).toEqual([expect.stringContaining('o título não segue')]);
  });
});

describe('formatProblems', () => {
  it('monta a lista em Markdown', () => {
    expect(formatProblems('Falta:', ['a', 'b'])).toBe('Falta:\n\n- a\n- b');
  });
});
