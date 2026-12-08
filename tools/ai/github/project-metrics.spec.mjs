import { describe, expect, it, vi } from 'vitest';

import {
  FIELD_NAMES,
  issueTimings,
  main,
  planWrites,
} from './project-metrics.mjs';

const CYCLE = FIELD_NAMES.cycle;
const LEAD = FIELD_NAMES.lead;
const REVIEW = FIELD_NAMES.review;

function pullRequest(overrides = {}) {
  return {
    number: 5,
    createdAt: '2026-12-01T10:00:00Z',
    mergedAt: '2026-12-02T10:00:00Z',
    firstCommitAt: '2026-12-01T08:00:00Z',
    firstReviewAt: '2026-12-01T12:00:00Z',
    ...overrides,
  };
}

const rawPullRequest = {
  number: 5,
  createdAt: '2026-12-01T10:00:00Z',
  mergedAt: '2026-12-02T10:00:00Z',
  commits: { nodes: [{ commit: { authoredDate: '2026-12-01T08:00:00Z' } }] },
  reviews: {
    nodes: [
      {
        submittedAt: '2026-12-01T12:00:00Z',
        author: { login: 'me', __typename: 'User' },
      },
    ],
  },
};

function itemNode(
  id,
  number,
  { closed = true, prs = [rawPullRequest], current = {}, labels = [] } = {},
) {
  const value = (key) =>
    current[key] === undefined ? null : { number: current[key] };
  return {
    id,
    cycle: value('cycle'),
    lead: value('lead'),
    review: value('review'),
    content: {
      __typename: 'Issue',
      number,
      createdAt: '2026-11-30T00:00:00Z',
      closedAt: closed ? '2026-12-02T10:00:00Z' : null,
      labels: { nodes: labels.map((name) => ({ name })) },
      closedByPullRequestsReferences: { nodes: prs },
    },
  };
}

describe('issueTimings', () => {
  const issue = {
    createdAt: '2026-11-30T00:00:00Z',
    closedAt: '2026-12-02T10:00:00Z',
    closedBy: [pullRequest()],
  };

  it('mede o pedido, o trabalho e a revisão em horas', () => {
    expect(issueTimings(issue)).toEqual({ cycle: 26, lead: 58, review: 2 });
  });

  it('deixa tudo em branco enquanto a issue está aberta', () => {
    expect(issueTimings({ ...issue, closedAt: null })).toEqual({
      cycle: null,
      lead: null,
      review: null,
    });
  });

  it('deixa cycle time e revisão em branco quando nenhum PR mesclado a fechou', () => {
    const result = issueTimings({
      ...issue,
      closedBy: [pullRequest({ mergedAt: null })],
    });

    expect(result).toEqual({ cycle: null, lead: 58, review: null });
  });

  it('não conta revisão que não existe', () => {
    const result = issueTimings({
      ...issue,
      closedBy: [pullRequest({ firstReviewAt: null })],
    });

    expect(result.review).toBeNull();
    expect(result.cycle).toBe(26);
  });

  it('limita o cycle time ao lead time quando o trabalho começou antes da issue', () => {
    const result = issueTimings({
      ...issue,
      closedBy: [pullRequest({ firstCommitAt: '2026-11-01T00:00:00Z' })],
    });

    expect(result.cycle).toBe(58);
  });

  it('usa o primeiro commit mais antigo e o PR mais antigo entre os que fecharam', () => {
    const result = issueTimings({
      ...issue,
      closedBy: [
        pullRequest({
          number: 6,
          createdAt: '2026-12-02T00:00:00Z',
          firstCommitAt: '2026-12-01T00:00:00Z',
          firstReviewAt: '2026-12-02T05:00:00Z',
        }),
        pullRequest(),
      ],
    });

    expect(result).toEqual({ cycle: 34, lead: 58, review: 2 });
  });
});

describe('planWrites', () => {
  it('planeja só os tempos calculados que diferem do valor atual', () => {
    const plan = planWrites([
      itemNode('A', 1),
      itemNode('B', 2, { current: { cycle: 26, lead: 58, review: 2 } }),
      itemNode('C', 3, { current: { cycle: 26, lead: 50, review: 2 } }),
      itemNode('D', 4, { closed: false }),
    ]);

    expect(plan.writes).toEqual([
      {
        itemId: 'A',
        number: 1,
        changes: [
          { name: CYCLE, value: 26 },
          { name: LEAD, value: 58 },
          { name: REVIEW, value: 2 },
        ],
      },
      { itemId: 'C', number: 3, changes: [{ name: LEAD, value: 58 }] },
    ]);
    expect(plan.unchanged).toBe(1);
    expect(plan.pending).toBe(1);
  });

  it('ignora a resposta da pesquisa, que não é trabalho', () => {
    const plan = planWrites([
      itemNode('S', 7, { labels: ['survey'] }),
      itemNode('A', 1, { labels: ['Docs'] }),
    ]);

    expect(plan.writes.map((write) => write.number)).toEqual([1]);
    expect(plan.unchanged).toBe(0);
    expect(plan.pending).toBe(0);
  });

  it('ignora o que não é issue', () => {
    const plan = planWrites([
      { id: 'P', content: { __typename: 'PullRequest' } },
      { id: 'D', content: { __typename: 'DraftIssue' } },
      { id: 'N', content: null },
    ]);

    expect(plan).toEqual({ writes: [], unchanged: 0, pending: 0 });
  });
});

function fakeGithub({
  fields = [],
  pages = [[itemNode('A', 1)]],
  project = true,
} = {}) {
  let next = 0;
  const handlers = {
    'fields(first:50)': () => ({
      user: {
        projectV2: project ? { id: 'P1', fields: { nodes: fields } } : null,
      },
    }),
    'items(first:50': () => {
      const nodes = pages[next] ?? [];
      next += 1;
      return {
        node: {
          items: {
            nodes,
            pageInfo: {
              hasNextPage: next < pages.length,
              endCursor: `c${next}`,
            },
          },
        },
      };
    },
    'createProjectV2Field(input': ({ input }) => ({
      createProjectV2Field: { projectV2Field: { id: `F-${input.name}` } },
    }),
    'updateProjectV2ItemFieldValue(input': () => ({
      updateProjectV2ItemFieldValue: { projectV2Item: { id: 'x' } },
    }),
  };
  return {
    graphql: vi.fn((query, variables) => {
      const key = Object.keys(handlers).find((part) => query.includes(part));
      return handlers[key](variables);
    }),
  };
}

function fakeDeps(options) {
  const output = { log: [], error: [] };
  return {
    output,
    deps: {
      github: fakeGithub(options),
      log: (text) => output.log.push(text),
      error: (text) => output.error.push(text),
    },
  };
}

const numberField = (name) => ({ id: `F-${name}`, name, dataType: 'NUMBER' });
const allFields = Object.values(FIELD_NAMES).map(numberField);
const callsTo = (deps, name) =>
  deps.github.graphql.mock.calls.filter(([query]) => query.includes(name));

describe('main', () => {
  it('mostra o uso com --help e recusa opção desconhecida', () => {
    const first = fakeDeps();
    const second = fakeDeps();

    expect(main(['--help'], first.deps)).toBe(0);
    expect(first.output.log[0]).toContain(
      'Uso: node tools/ai/github/project-metrics.mjs',
    );
    expect(main(['--nada'], second.deps)).toBe(2);
    expect(second.output.error[0]).toContain('Uso:');
  });

  it('em --dry-run diz o que criaria e gravaria, sem escrever', () => {
    const { deps, output } = fakeDeps();

    expect(main(['--dry-run'], deps)).toBe(0);

    expect(output.log[0]).toContain('simulação, nada foi gravado');
    expect(output.log[0]).toContain(
      `Campos a criar: ${Object.values(FIELD_NAMES).join(', ')}`,
    );
    expect(output.log[0]).toContain(
      `#1: ${CYCLE} = 26; ${LEAD} = 58; ${REVIEW} = 2`,
    );
    expect(callsTo(deps, 'mutation')).toEqual([]);
  });

  it('cria os campos que faltam e grava os valores', () => {
    const { deps, output } = fakeDeps();

    expect(main([], deps)).toBe(0);

    expect(callsTo(deps, 'createProjectV2Field')).toHaveLength(3);
    const writes = callsTo(deps, 'updateProjectV2ItemFieldValue');
    expect(writes.map(([, { input }]) => input)).toEqual([
      {
        projectId: 'P1',
        itemId: 'A',
        fieldId: `F-${CYCLE}`,
        value: { number: 26 },
      },
      {
        projectId: 'P1',
        itemId: 'A',
        fieldId: `F-${LEAD}`,
        value: { number: 58 },
      },
      {
        projectId: 'P1',
        itemId: 'A',
        fieldId: `F-${REVIEW}`,
        value: { number: 2 },
      },
    ]);
    expect(output.log[0]).toContain('Project 6: gravado.');
    expect(output.log[0]).toContain('Issues com valor gravado: 1');
  });

  it('não grava nada na segunda execução, com os campos e valores já iguais', () => {
    const { deps, output } = fakeDeps({
      fields: allFields,
      pages: [
        [itemNode('A', 1, { current: { cycle: 26, lead: 58, review: 2 } })],
      ],
    });

    expect(main([], deps)).toBe(0);

    expect(callsTo(deps, 'mutation')).toEqual([]);
    expect(output.log[0]).toContain('Campos criados: nenhum.');
    expect(output.log[0]).toContain(
      'Issues com valor gravado: 0; já iguais: 1',
    );
  });

  it('lê todas as páginas de itens', () => {
    const { deps, output } = fakeDeps({
      fields: allFields,
      pages: [[itemNode('A', 1)], [itemNode('B', 2)]],
    });

    expect(main(['--dry-run'], deps)).toBe(0);

    expect(output.log[0]).toContain('Issues com valor a gravar: 2');
    expect(callsTo(deps, 'items(first:50').at(-1)[1].cursor).toBe('c1');
  });

  it('recusa campo com o nome certo e tipo errado', () => {
    const { deps, output } = fakeDeps({
      fields: [{ id: 'X', name: CYCLE, dataType: 'TEXT' }],
    });

    expect(main([], deps)).toBe(2);
    expect(output.error[0]).toContain(
      `o campo ${CYCLE} existe, mas não é numérico (TEXT)`,
    );
    expect(callsTo(deps, 'mutation')).toEqual([]);
  });

  it('sai com 1 quando o Project não existe', () => {
    const { deps, output } = fakeDeps({ project: false });

    expect(main([], deps)).toBe(1);
    expect(output.error[0]).toBe(
      'Falha ao gravar os campos do Project: o Project 6 não foi encontrado',
    );
  });

  it('sai com 1 quando os itens passam de 50 páginas', () => {
    const { deps, output } = fakeDeps({
      fields: allFields,
      pages: Array.from({ length: 60 }, () => []),
    });

    expect(main([], deps)).toBe(1);
    expect(output.error[0]).toContain('mais de 50 páginas de itens no Project');
  });
});
