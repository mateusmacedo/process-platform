import { afterEach, describe, expect, it, vi } from 'vitest';

import {
  collectMetricsData,
  fetchIssues,
  fetchMainRuns,
  fetchPullRequests,
  fetchReleases,
  fetchSonar,
  fetchSurvey,
  httpGetJson,
  normalizePullRequest,
  sonarProjectKey,
} from './metrics-fetch.mjs';
import { lastWeeks } from './metrics-time.mjs';

const NOW = new Date('2026-12-08T12:00:00Z');
const weeks = lastWeeks(NOW, 12);
const SINCE = weeks[0].start;

const CI_SUITE = {
  conclusion: 'SUCCESS',
  workflowRun: {
    event: 'pull_request',
    createdAt: '2026-12-02T10:00:00Z',
    updatedAt: '2026-12-02T10:03:00Z',
    workflow: { name: 'CI' },
  },
};
const OTHER_SUITES = [
  {
    conclusion: 'SUCCESS',
    workflowRun: {
      event: 'pull_request',
      createdAt: '2026-12-02T10:00:00Z',
      updatedAt: '2026-12-02T10:01:00Z',
      workflow: { name: 'PR rules' },
    },
  },
  { conclusion: null, workflowRun: null },
];

function pullRequestNode(number, overrides = {}) {
  return {
    number,
    title: 'feat(x): [GH-1] work',
    headRefName: 'feat/GH-1-work',
    isDraft: false,
    createdAt: '2026-12-02T09:00:00Z',
    updatedAt: '2026-12-05T09:00:00Z',
    mergedAt: '2026-12-05T09:00:00Z',
    closedAt: '2026-12-05T09:00:00Z',
    labels: { nodes: [{ name: 'Docs' }] },
    commits: {
      nodes: [
        { commit: { authoredDate: '2026-12-02T08:00:00Z' } },
        { commit: { authoredDate: '2026-12-01T08:00:00Z' } },
      ],
    },
    reviews: {
      nodes: [
        {
          submittedAt: '2026-12-02T09:30:00Z',
          author: { login: 'robot', __typename: 'Bot' },
        },
        { submittedAt: null, author: { login: 'me', __typename: 'User' } },
        {
          submittedAt: '2026-12-02T12:00:00Z',
          author: { login: 'me', __typename: 'User' },
        },
      ],
    },
    mergeCommit: { oid: 'abc' },
    closingIssuesReferences: { nodes: [{ number: 9 }] },
    lastCommit: {
      nodes: [
        { commit: { checkSuites: { nodes: [CI_SUITE, ...OTHER_SUITES] } } },
      ],
    },
    ...overrides,
  };
}

function page(nodes, endCursor = null) {
  return { nodes, pageInfo: { hasNextPage: Boolean(endCursor), endCursor } };
}

function fakeGithub(handlers) {
  return {
    graphql: vi.fn((query, variables) => {
      const key = Object.keys(handlers).find((part) => query.includes(part));
      return handlers[key](variables);
    }),
  };
}

const pullRequestsOf = (handler) => ({
  'pullRequests(first:50': (variables) => ({
    repository: { pullRequests: handler(variables) },
  }),
});

afterEach(() => vi.unstubAllGlobals());

describe('normalizePullRequest', () => {
  it('lê primeiro commit, primeira revisão humana, issues e runs do CI', () => {
    const result = normalizePullRequest(pullRequestNode(7));

    expect(result).toMatchObject({
      number: 7,
      branch: 'feat/GH-1-work',
      draft: false,
      labels: ['Docs'],
      firstCommitAt: '2026-12-01T08:00:00Z',
      firstReviewAt: '2026-12-02T12:00:00Z',
      mergeCommit: 'abc',
      closes: [9],
    });
    expect(result.ciRuns).toEqual([
      {
        commit: null,
        createdAt: '2026-12-02T10:00:00Z',
        updatedAt: '2026-12-02T10:03:00Z',
        conclusion: 'SUCCESS',
        event: 'pull_request',
      },
    ]);
  });

  it('aceita o PR com poucos campos, como o de closedByPullRequestsReferences', () => {
    expect(
      normalizePullRequest({ number: 3, createdAt: '2026-12-01T00:00:00Z' }),
    ).toEqual({
      number: 3,
      title: '',
      branch: '',
      draft: false,
      createdAt: '2026-12-01T00:00:00Z',
      mergedAt: null,
      closedAt: null,
      labels: [],
      firstCommitAt: null,
      firstReviewAt: null,
      mergeCommit: null,
      closes: [],
      ciRuns: [],
    });
  });
});

describe('fetchPullRequests', () => {
  it('traz os PRs abertos de qualquer idade e para ao achar um sem atividade na janela', () => {
    const github = fakeGithub(
      pullRequestsOf(({ states }) =>
        states.length === 1
          ? page([
              pullRequestNode(7, {
                updatedAt: '2026-01-01T00:00:00Z',
                mergedAt: null,
              }),
            ])
          : page(
              [
                pullRequestNode(8),
                pullRequestNode(9, { updatedAt: '2026-09-01T00:00:00Z' }),
              ],
              'next',
            ),
      ),
    );

    const result = fetchPullRequests(github, SINCE);

    expect(result.map((item) => item.number)).toEqual([7, 8]);
    expect(github.graphql).toHaveBeenCalledTimes(2);
  });

  it('segue o cursor até a última página', () => {
    const github = fakeGithub(
      pullRequestsOf(({ states, cursor }) => {
        if (states.length === 1) return page([]);
        return cursor === null
          ? page([pullRequestNode(8)], 'c1')
          : page([pullRequestNode(10)]);
      }),
    );

    const result = fetchPullRequests(github, SINCE);

    expect(result.map((item) => item.number)).toEqual([8, 10]);
    expect(github.graphql.mock.calls.at(-1)[1].cursor).toBe('c1');
  });

  it('recusa resultado de mais de 50 páginas', () => {
    const github = fakeGithub(
      pullRequestsOf(() => page([pullRequestNode(8)], 'more')),
    );

    expect(() => fetchPullRequests(github, SINCE)).toThrow(
      /mais de 50 páginas/,
    );
  });
});

describe('fetchIssues', () => {
  it('normaliza as issues com atividade na janela e para nas mais antigas', () => {
    const github = fakeGithub({
      'issues(first:100': () => ({
        repository: {
          issues: page(
            [
              {
                number: 1,
                createdAt: '2026-12-01T00:00:00Z',
                updatedAt: '2026-12-02T00:00:00Z',
                closedAt: '2026-12-02T00:00:00Z',
                issueType: { name: 'Bug' },
                labels: { nodes: [{ name: 'Bug' }] },
              },
              {
                number: 2,
                createdAt: '2026-12-03T00:00:00Z',
                updatedAt: '2026-12-03T00:00:00Z',
                closedAt: null,
                issueType: null,
                labels: { nodes: [] },
              },
              {
                number: 3,
                createdAt: '2026-01-01T00:00:00Z',
                updatedAt: '2026-01-02T00:00:00Z',
                closedAt: null,
                issueType: null,
                labels: { nodes: [] },
              },
            ],
            'next',
          ),
        },
      }),
    });

    expect(fetchIssues(github, SINCE)).toEqual([
      {
        number: 1,
        createdAt: '2026-12-01T00:00:00Z',
        closedAt: '2026-12-02T00:00:00Z',
        labels: ['Bug'],
        type: 'Bug',
      },
      {
        number: 2,
        createdAt: '2026-12-03T00:00:00Z',
        closedAt: null,
        labels: [],
        type: null,
      },
    ]);
  });

  it('deixa de fora a resposta da pesquisa, que não é trabalho', () => {
    const issueNode = (number, labels) => ({
      number,
      createdAt: '2026-12-03T00:00:00Z',
      updatedAt: '2026-12-03T00:00:00Z',
      closedAt: '2026-12-04T00:00:00Z',
      issueType: { name: 'Task' },
      labels: { nodes: labels.map((name) => ({ name })) },
    });
    const github = fakeGithub({
      'issues(first:100': () => ({
        repository: {
          issues: page([issueNode(1, ['Docs']), issueNode(2, ['survey'])]),
        },
      }),
    });

    expect(fetchIssues(github, SINCE).map((item) => item.number)).toEqual([1]);
  });
});

describe('fetchMainRuns', () => {
  const history = (nodes) => ({
    'history(first:100': () => ({
      repository: { ref: { target: { history: page(nodes) } } },
    }),
  });

  it('lista os runs do CI de cada commit da main com o SHA', () => {
    const github = fakeGithub(
      history([
        { oid: 'c1', checkSuites: { nodes: [CI_SUITE, ...OTHER_SUITES] } },
        { oid: 'c2', checkSuites: { nodes: OTHER_SUITES } },
      ]),
    );

    const runs = fetchMainRuns(github, SINCE);

    expect(runs).toHaveLength(1);
    expect(runs[0]).toMatchObject({ commit: 'c1', conclusion: 'SUCCESS' });
    expect(github.graphql.mock.calls[0][1]).toMatchObject({
      ref: 'refs/heads/main',
      since: SINCE.toISOString(),
    });
  });

  it('devolve lista vazia quando a main não existe', () => {
    const github = fakeGithub({
      'history(first:100': () => ({ repository: { ref: null } }),
    });

    expect(fetchMainRuns(github, SINCE)).toEqual([]);
  });
});

describe('fetchReleases', () => {
  it('ignora rascunho e release sem publicação', () => {
    const github = fakeGithub({
      'releases(first:100': () => ({
        repository: {
          releases: {
            nodes: [
              {
                tagName: 'v1',
                publishedAt: '2026-12-02T00:00:00Z',
                isDraft: false,
              },
              { tagName: 'v2', publishedAt: null, isDraft: false },
              {
                tagName: 'v3',
                publishedAt: '2026-12-03T00:00:00Z',
                isDraft: true,
              },
            ],
          },
        },
      }),
    });

    expect(fetchReleases(github)).toEqual([
      { tag: 'v1', publishedAt: '2026-12-02T00:00:00Z' },
    ]);
  });
});

describe('fetchSurvey', () => {
  it('busca pela label survey e guarda só as issues com notas', () => {
    const github = fakeGithub({
      'search(query': () => ({
        search: {
          nodes: [
            {
              createdAt: '2026-12-02T00:00:00Z',
              body: '### Satisfação com o fluxo\n\n4 - Satisfeito',
            },
            { createdAt: '2026-12-03T00:00:00Z', body: 'sem formulário' },
          ],
        },
      }),
    });

    const result = fetchSurvey(github, SINCE);

    expect(result).toEqual([
      {
        createdAt: '2026-12-02T00:00:00Z',
        satisfaction: 4,
        cognitiveLoad: null,
        flow: null,
        comment: '',
      },
    ]);
    expect(github.graphql.mock.calls[0][1].search).toBe(
      'repo:mateusmacedo/process-platform is:issue label:survey created:>=2026-09-21',
    );
  });
});

describe('sonarProjectKey', () => {
  it('lê a chave do sonar-project.properties', () => {
    expect(
      sonarProjectKey('sonar.organization=x\nsonar.projectKey= key_1 \n'),
    ).toBe('key_1');
  });

  it('falha quando a chave não existe', () => {
    expect(() => sonarProjectKey('sonar.organization=x')).toThrow(
      /sonar\.projectKey/,
    );
  });
});

describe('fetchSonar', () => {
  const answers = {
    'qualitygates/project_status': {
      projectStatus: {
        status: 'ERROR',
        conditions: [
          { metricKey: 'new_coverage', status: 'ERROR' },
          { metricKey: 'new_bugs', status: 'OK' },
        ],
      },
    },
    'measures/component': {
      component: {
        measures: [{ metric: 'coverage', value: '95.9' }, { metric: 'bugs' }],
      },
    },
    'measures/search_history': {
      measures: [
        {
          metric: 'coverage',
          history: [
            { date: '2026-12-02T20:42:42+0000', value: '97.2' },
            { date: '2026-12-03T20:42:42+0000' },
          ],
        },
      ],
    },
  };
  const fetchJson = (extra = {}) =>
    vi.fn(async (url) => {
      const key = Object.keys(answers).find((part) => url.includes(part));
      return { ...answers, ...extra }[key];
    });

  it('junta o gate, as medidas e o histórico de cobertura da API pública', async () => {
    const fetcher = fetchJson();

    const result = await fetchSonar(fetcher, 'key_1', SINCE);

    expect(result).toEqual({
      gate: 'ERROR',
      failedConditions: ['new_coverage'],
      measures: { coverage: 95.9 },
      coverageHistory: [{ at: '2026-12-02T20:42:42+0000', value: 97.2 }],
    });
    expect(fetcher.mock.calls[0][0]).toBe(
      'https://sonarcloud.io/api/qualitygates/project_status?projectKey=key_1',
    );
    expect(fetcher.mock.calls[2][0]).toContain('from=2026-09-21');
  });

  it('aceita a ausência da série de cobertura', async () => {
    const result = await fetchSonar(
      fetchJson({ 'measures/search_history': { measures: [] } }),
      'key_1',
      SINCE,
    );

    expect(result.coverageHistory).toEqual([]);
  });

  it('devolve o erro em vez de falhar quando o SonarCloud não responde', async () => {
    const result = await fetchSonar(
      vi.fn(async () => {
        throw new Error('sonarcloud.io respondeu 503');
      }),
      'key_1',
      SINCE,
    );

    expect(result).toEqual({ error: 'sonarcloud.io respondeu 503' });
  });
});

describe('httpGetJson', () => {
  it('devolve o JSON da resposta', async () => {
    const fetcher = vi.fn(async () => ({
      ok: true,
      json: async () => ({ a: 1 }),
    }));
    vi.stubGlobal('fetch', fetcher);

    await expect(httpGetJson('https://sonarcloud.io/api/x')).resolves.toEqual({
      a: 1,
    });
    expect(fetcher.mock.calls[0][1].headers).toEqual({
      Accept: 'application/json',
    });
  });

  it('falha com o host e o status quando a resposta não é 2xx', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => ({ ok: false, status: 503 })),
    );

    await expect(httpGetJson('https://sonarcloud.io/api/x')).rejects.toThrow(
      'sonarcloud.io respondeu 503',
    );
  });
});

describe('collectMetricsData', () => {
  it('reúne GitHub e SonarCloud e junta os runs do CI dos PRs e da main', async () => {
    const github = fakeGithub({
      ...pullRequestsOf(({ states }) =>
        page(states.length === 1 ? [] : [pullRequestNode(8)]),
      ),
      'issues(first:100': () => ({ repository: { issues: page([]) } }),
      'history(first:100': () => ({
        repository: {
          ref: {
            target: {
              history: page([
                { oid: 'c1', checkSuites: { nodes: [CI_SUITE] } },
              ]),
            },
          },
        },
      }),
      'releases(first:100': () => ({
        repository: { releases: { nodes: [] } },
      }),
      'search(query': () => ({ search: { nodes: [] } }),
    });
    const fetchJson = vi.fn(async () => {
      throw new Error('sem rede');
    });

    const data = await collectMetricsData({
      github,
      fetchJson,
      now: NOW,
      weeks,
      sonarKey: 'key_1',
    });

    expect(data.pullRequests.map((item) => item.number)).toEqual([8]);
    expect(data.ciRuns).toHaveLength(2);
    expect(data.mainRuns).toHaveLength(1);
    expect(data.sonar).toEqual({ error: 'sem rede' });
    expect(data.now).toBe(NOW);
  });
});
