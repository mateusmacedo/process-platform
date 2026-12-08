import { describe, expect, it, vi } from 'vitest';

import {
  findReportIssue,
  nearestMilestone,
  publishReport,
  resolveReportIssue,
} from './metrics-issue.mjs';
import { REPORT_TITLE } from './metrics-render.mjs';

const IDS = {
  repository: {
    id: 'R1',
    issueTypes: {
      nodes: [
        { id: 'T1', name: 'Task' },
        { id: 'T2', name: 'Bug' },
      ],
    },
    labels: {
      nodes: [
        { id: 'L1', name: 'Docs' },
        { id: 'L2', name: 'area:ci' },
        { id: 'L3', name: 'Bug' },
      ],
    },
    milestones: {
      nodes: [
        { id: 'M1', title: '02 Modelagem', dueOn: '2026-12-12T00:00:00Z' },
        { id: 'M2', title: '03 Execução', dueOn: '2026-12-15T00:00:00Z' },
      ],
    },
  },
  user: { id: 'U1' },
};

function fakeGithub({ found = [], ids = IDS, pinFails = false } = {}) {
  const handlers = {
    'search(query': () => ({ search: { nodes: found } }),
    'issueTypes(first': () => ids,
    'createIssue(input': () => ({
      createIssue: { issue: { id: 'I9', number: 40, url: 'https://issue/40' } },
    }),
    'updateIssue(input': () => ({ updateIssue: { issue: { id: 'I1' } } }),
    'pinIssue(input': () => {
      if (pinFails) throw new Error('Resource not accessible by integration');
      return { pinIssue: { issue: { id: 'I9' } } };
    },
  };
  return {
    graphql: vi.fn((query, variables) => {
      const key = Object.keys(handlers).find((part) => query.includes(part));
      return handlers[key](variables);
    }),
  };
}

const callsTo = (github, mutation) =>
  github.graphql.mock.calls.filter(([query]) => query.includes(mutation));

describe('findReportIssue', () => {
  it('escolhe a de menor número com exatamente o título do relatório', () => {
    const github = fakeGithub({
      found: [
        {
          id: 'I23',
          number: 23,
          title: `${REPORT_TITLE} (DORA, DevEx e SPACE)`,
        },
        { id: 'I40', number: 40, title: REPORT_TITLE },
        { id: 'I31', number: 31, title: REPORT_TITLE },
      ],
    });

    expect(findReportIssue(github).number).toBe(31);
    expect(github.graphql.mock.calls[0][1].search).toBe(
      `repo:mateusmacedo/process-platform is:issue in:title "${REPORT_TITLE}"`,
    );
  });

  it('devolve null quando a issue ainda não existe', () => {
    expect(findReportIssue(fakeGithub())).toBeNull();
  });
});

describe('nearestMilestone', () => {
  it('escolhe a primeira com prazo, ou a primeira aberta sem nenhum prazo', () => {
    expect(
      nearestMilestone([
        { id: 'A', dueOn: null },
        { id: 'B', dueOn: '2026-12-12T00:00:00Z' },
      ]).id,
    ).toBe('B');
    expect(nearestMilestone([{ id: 'A', dueOn: null }]).id).toBe('A');
    expect(nearestMilestone([])).toBeUndefined();
  });
});

describe('resolveReportIssue', () => {
  it('monta a criação completa: responsável, labels, issue type e milestone', () => {
    const resolved = resolveReportIssue(IDS);

    expect(resolved.problems).toEqual([]);
    expect(resolved.milestone).toBe('02 Modelagem');
    expect(resolved.input).toEqual({
      repositoryId: 'R1',
      title: REPORT_TITLE,
      assigneeIds: ['U1'],
      labelIds: ['L1', 'L2'],
      milestoneId: 'M1',
      issueTypeId: 'T1',
    });
  });

  it('lista tudo o que falta no GitHub', () => {
    const resolved = resolveReportIssue({
      repository: {
        id: 'R1',
        issueTypes: { nodes: [] },
        labels: { nodes: [{ id: 'L1', name: 'Docs' }] },
        milestones: { nodes: [] },
      },
      user: null,
    });

    expect(resolved.problems).toEqual([
      'a label area:ci não existe em mateusmacedo/process-platform',
      'o issue type Task não existe',
      'não há milestone aberta',
      'o responsável mateusmacedo não foi encontrado',
    ]);
  });
});

describe('publishReport', () => {
  it('atualiza o corpo da issue que já existe', () => {
    const github = fakeGithub({
      found: [
        { id: 'I1', number: 31, title: REPORT_TITLE, url: 'https://issue/31' },
      ],
    });

    const result = publishReport(github, 'corpo novo');

    expect(result).toEqual({ url: 'https://issue/31', created: false });
    expect(callsTo(github, 'updateIssue')[0][1]).toEqual({
      input: { id: 'I1', body: 'corpo novo' },
    });
    expect(callsTo(github, 'createIssue')).toHaveLength(0);
  });

  it('cria a issue completa, com o relatório no corpo, e a fixa', () => {
    const github = fakeGithub();

    const result = publishReport(github, 'corpo novo');

    expect(result).toEqual({
      url: 'https://issue/40',
      created: true,
      milestone: '02 Modelagem',
      pinned: true,
    });
    expect(callsTo(github, 'createIssue')[0][1].input).toMatchObject({
      body: 'corpo novo',
      labelIds: ['L1', 'L2'],
      issueTypeId: 'T1',
      milestoneId: 'M1',
      assigneeIds: ['U1'],
    });
    expect(callsTo(github, 'pinIssue')[0][1]).toEqual({
      input: { issueId: 'I9' },
    });
  });

  it('cria mesmo quando o token não pode fixar e avisa que não fixou', () => {
    const result = publishReport(fakeGithub({ pinFails: true }), 'corpo');

    expect(result).toMatchObject({ created: true, pinned: false });
  });

  it('recusa criar incompleta quando falta algo no GitHub', () => {
    const github = fakeGithub({
      ids: {
        ...IDS,
        repository: { ...IDS.repository, milestones: { nodes: [] } },
      },
    });

    expect(() => publishReport(github, 'corpo')).toThrow(
      'a issue do relatório não foi criada: não há milestone aberta',
    );
    expect(callsTo(github, 'createIssue')).toHaveLength(0);
  });
});
