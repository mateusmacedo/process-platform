import { describe, expect, it, vi } from 'vitest';

import {
  findReportIssue,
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
        { id: 'M1', title: '02 Modelagem' },
        { id: 'M2', title: 'Escoteiros' },
        { id: 'M3', title: 'Security and Quality' },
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

describe('resolveReportIssue', () => {
  it('monta a criação completa, na milestone de segurança e qualidade', () => {
    const resolved = resolveReportIssue(IDS);

    expect(resolved.problems).toEqual([]);
    expect(resolved.milestone).toBe('Security and Quality');
    expect(resolved.input).toEqual({
      repositoryId: 'R1',
      title: REPORT_TITLE,
      assigneeIds: ['U1'],
      labelIds: ['L1', 'L2'],
      milestoneId: 'M3',
      issueTypeId: 'T1',
    });
  });

  it('não usa outra milestone aberta quando a do relatório falta', () => {
    const resolved = resolveReportIssue({
      ...IDS,
      repository: {
        ...IDS.repository,
        milestones: { nodes: [{ id: 'M1', title: '02 Modelagem' }] },
      },
    });

    expect(resolved.problems).toEqual([
      'a milestone Security and Quality não existe ou está fechada',
    ]);
    expect(resolved.input.milestoneId).toBeUndefined();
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
      'a milestone Security and Quality não existe ou está fechada',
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
      milestone: 'Security and Quality',
      pinned: true,
    });
    expect(callsTo(github, 'createIssue')[0][1].input).toMatchObject({
      body: 'corpo novo',
      labelIds: ['L1', 'L2'],
      issueTypeId: 'T1',
      milestoneId: 'M3',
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
      'a issue do relatório não foi criada: a milestone Security and Quality não existe ou está fechada',
    );
    expect(callsTo(github, 'createIssue')).toHaveLength(0);
  });
});
