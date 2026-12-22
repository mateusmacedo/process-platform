import { describe, expect, it } from 'vitest';

import {
  activity,
  calculateMetrics,
  changeFailureRate,
  changeLeadTime,
  ciDuration,
  deliveryFrequency,
  firstReview,
  flow,
  isBug,
  isCorrection,
  mergedPullRequests,
  restoration,
  sonarSummary,
} from './metrics-calculate.mjs';
import { lastWeeks } from './metrics-time.mjs';

const NOW = new Date('2026-12-08T12:00:00Z');
const weeks = lastWeeks(NOW, 3);

function pr(number, overrides = {}) {
  return {
    number,
    title: `feat(x): [GH-${number}] work`,
    branch: `feat/GH-${number}-work`,
    draft: false,
    createdAt: '2026-11-23T00:00:00Z',
    mergedAt: null,
    closedAt: null,
    labels: [],
    firstCommitAt: null,
    firstReviewAt: null,
    mergeCommit: null,
    closes: [],
    ciRuns: [],
    ...overrides,
  };
}

function issue(number, overrides = {}) {
  return {
    number,
    createdAt: '2026-11-23T00:00:00Z',
    closedAt: null,
    labels: [],
    type: null,
    ...overrides,
  };
}

function run(commit, createdAt, updatedAt, conclusion) {
  return { commit, createdAt, updatedAt, conclusion };
}

const pullRequests = [
  pr(1, {
    createdAt: '2026-11-23T20:00:00Z',
    mergedAt: '2026-11-24T12:00:00Z',
    firstCommitAt: '2026-11-24T00:00:00Z',
    mergeCommit: 'a',
    closes: [10],
  }),
  pr(2, {
    createdAt: '2026-11-29T10:00:00Z',
    mergedAt: '2026-12-01T12:00:00Z',
    firstCommitAt: '2026-11-30T12:00:00Z',
    firstReviewAt: '2026-11-29T12:00:00Z',
    mergeCommit: 'b',
  }),
  pr(3, {
    labels: ['Feature', 'area:ci'],
    createdAt: '2026-12-01T00:00:00Z',
    mergedAt: '2026-12-02T12:00:00Z',
    firstCommitAt: '2026-12-01T00:00:00Z',
    mergeCommit: 'c',
  }),
  pr(4, {
    title: 'fix(x): [GH-4] correction',
    branch: 'fix/GH-4-correction',
    labels: ['Bug', 'area:ci'],
    createdAt: '2026-12-02T20:00:00Z',
    mergedAt: '2026-12-03T12:00:00Z',
    firstCommitAt: '2026-12-02T12:00:00Z',
    mergeCommit: 'd',
  }),
  pr(5, {
    createdAt: '2026-09-30T00:00:00Z',
    mergedAt: '2026-10-01T00:00:00Z',
    firstCommitAt: '2026-09-30T00:00:00Z',
  }),
  pr(6, { createdAt: '2026-12-07T08:00:00Z' }),
];

const issues = [
  issue(10, { closedAt: '2026-11-24T12:00:00Z' }),
  issue(11, {
    createdAt: '2026-11-24T00:00:00Z',
    closedAt: '2026-11-25T00:00:00Z',
  }),
  issue(12, { createdAt: '2026-12-07T10:00:00Z' }),
  issue(30, {
    createdAt: '2026-12-01T00:00:00Z',
    closedAt: '2026-12-01T06:00:00Z',
    labels: ['Bug'],
  }),
  issue(31, { createdAt: '2026-12-05T00:00:00Z', type: 'Bug' }),
];

const mainRuns = [
  run('a', '2026-11-24T12:01:00Z', '2026-11-24T12:05:00Z', 'SUCCESS'),
  run('b', '2026-12-01T12:01:00Z', '2026-12-01T12:10:00Z', 'FAILURE'),
  run('r', '2026-12-01T14:00:00Z', '2026-12-01T14:30:00Z', 'SUCCESS'),
  run('d', '2026-12-03T12:01:00Z', '2026-12-03T12:05:00Z', 'SUCCESS'),
  run('x', '2026-12-04T12:00:00Z', '2026-12-04T12:30:00Z', 'CANCELLED'),
  run('e', '2026-12-07T12:00:00Z', '2026-12-07T12:10:00Z', 'FAILURE'),
  run('old', '2026-10-01T12:00:00Z', '2026-10-01T12:10:00Z', 'FAILURE'),
];

const ciRuns = [
  run(null, '2026-11-24T10:00:00Z', '2026-11-24T10:02:00Z', 'SUCCESS'),
  run(null, '2026-12-01T10:00:00Z', '2026-12-01T10:04:00Z', 'FAILURE'),
  run(null, '2026-12-02T10:00:00Z', '2026-12-02T10:10:00Z', 'SUCCESS'),
  run(null, '2026-12-03T10:00:00Z', '2026-12-03T10:30:00Z', 'CANCELLED'),
  run(null, '2026-10-01T10:00:00Z', '2026-10-01T10:05:00Z', 'SUCCESS'),
  run(null, '2026-12-07T10:00:00Z', '2026-12-07T10:01:00Z', null),
];

const releases = [
  { tag: 'v1', publishedAt: '2026-12-02T00:00:00Z' },
  { tag: 'old', publishedAt: '2026-01-01T00:00:00Z' },
];

const data = {
  now: NOW,
  weeks,
  pullRequests,
  issues,
  releases,
  mainRuns,
  ciRuns,
  sonar: null,
  survey: [],
};

describe('isCorrection e isBug', () => {
  it('reconhece correção por label, branch ou título', () => {
    expect(isCorrection(pr(1, { labels: ['Bug'] }))).toBe(true);
    expect(isCorrection(pr(2, { branch: 'revert/GH-2-undo' }))).toBe(true);
    expect(isCorrection(pr(3, { title: 'Revert "feat: work"' }))).toBe(true);
    expect(isCorrection(pr(4))).toBe(false);
  });

  it('reconhece bug por label ou por issue type', () => {
    expect(isBug(issue(1, { labels: ['Bug'] }))).toBe(true);
    expect(isBug(issue(2, { type: 'Bug' }))).toBe(true);
    expect(isBug(issue(3, { labels: ['Feature'], type: 'Feature' }))).toBe(
      false,
    );
  });
});

describe('deliveryFrequency', () => {
  it('conta merges na main e releases por semana da janela', () => {
    const result = deliveryFrequency(data);

    expect(result.merges).toEqual([1, 3, 0]);
    expect(result.releases).toEqual([0, 1, 0]);
    expect(result.totalMerges).toBe(4);
    expect(result.totalReleases).toBe(1);
  });

  it('lista os PRs mesclados na janela do mais antigo ao mais novo', () => {
    expect(mergedPullRequests(data).map((item) => item.number)).toEqual([
      1, 2, 3, 4,
    ]);
  });
});

describe('changeLeadTime', () => {
  it('mede do primeiro commit ao merge, com mediana por semana', () => {
    const result = changeLeadTime(data);

    expect(result.weekly).toEqual([12, 24, null]);
    expect(result.overall).toEqual({
      count: 4,
      median: 24,
      p90: 36,
      average: 24,
    });
  });

  it('ignora o PR sem primeiro commit', () => {
    const result = changeLeadTime({
      ...data,
      pullRequests: [pr(1, { mergedAt: '2026-11-24T12:00:00Z' })],
    });

    expect(result.overall.count).toBe(0);
  });
});

describe('changeFailureRate', () => {
  it('conta o merge com CI vermelho na main e o seguido de correção', () => {
    const result = changeFailureRate(data);

    expect(result.failedNumbers).toEqual([2, 3]);
    expect(result.failed).toBe(2);
    expect(result.total).toBe(4);
    expect(result.overall).toBe(50);
    expect(result.weekly[0]).toBe(0);
    expect(result.weekly[1]).toBeCloseTo(66.67, 1);
    expect(result.weekly[2]).toBeNull();
  });

  it('não liga a correção ao merge de mais de 7 dias antes', () => {
    const result = changeFailureRate({
      ...data,
      mainRuns: [],
      pullRequests: [
        pr(1, {
          labels: ['Feature', 'area:ci'],
          mergedAt: '2026-11-24T12:00:00Z',
        }),
        pr(2, {
          title: 'fix(x): [GH-2] late',
          labels: ['Bug', 'area:ci'],
          mergedAt: '2026-12-07T12:00:00Z',
        }),
      ],
    });

    expect(result.failed).toBe(0);
    expect(result.overall).toBe(0);
  });

  it.each([
    [
      'o antecessor só de documentação',
      ['Docs', 'area:ci'],
      ['Bug', 'area:ci'],
    ],
    [
      'um antecessor sem área em comum com a correção',
      ['Feature', 'area:tooling'],
      ['Bug', 'area:ci'],
    ],
    [
      'só a área docs em comum',
      ['Feature', 'area:ci', 'area:docs'],
      ['Bug', 'area:tooling', 'area:docs'],
    ],
    ['um antecessor sem nenhuma área', ['Feature'], ['Bug', 'area:ci']],
    ['uma correção sem nenhuma área', ['Feature', 'area:ci'], ['Bug']],
  ])('não conta o merge seguido de correção: %s', (_case, before, after) => {
    const result = changeFailureRate({
      ...data,
      mainRuns: [],
      pullRequests: [
        pr(1, { labels: before, mergedAt: '2026-12-01T12:00:00Z' }),
        pr(2, {
          title: 'fix(x): [GH-2] correction',
          labels: after,
          mergedAt: '2026-12-02T12:00:00Z',
        }),
      ],
    });

    expect(result.failedNumbers).toEqual([]);
  });

  it('conta o merge seguido de correção com uma área de código em comum', () => {
    const result = changeFailureRate({
      ...data,
      mainRuns: [],
      pullRequests: [
        pr(1, {
          labels: ['Feature', 'area:ci', 'area:tooling', 'area:docs'],
          mergedAt: '2026-12-01T12:00:00Z',
        }),
        pr(2, {
          title: 'fix(x): [GH-2] correction',
          labels: ['Bug', 'area:tooling', 'area:docs'],
          mergedAt: '2026-12-02T12:00:00Z',
        }),
      ],
    });

    expect(result.failedNumbers).toEqual([1]);
  });

  it('devolve taxa nula sem merges', () => {
    const result = changeFailureRate({ ...data, pullRequests: [] });

    expect(result.overall).toBeNull();
    expect(result.total).toBe(0);
  });
});

describe('restoration', () => {
  const result = restoration(data);

  it('mede issue Bug fechada e lista a que segue aberta', () => {
    expect(result.bugs.resolved).toEqual([{ number: 30, hours: 6 }]);
    expect(result.bugs.open).toEqual([31]);
    expect(result.bugs.summary.median).toBe(6);
  });

  it('mede a main vermelha até o próximo run verde e o episódio aberto', () => {
    expect(result.main.resolved).toHaveLength(1);
    expect(result.main.resolved[0].hours).toBeCloseTo(2.333, 2);
    expect(result.main.open.from).toBe('2026-12-07T12:10:00Z');
    expect(result.main.open.hours).toBeCloseTo(23.833, 2);
  });

  it('não tem episódio aberto quando a main termina verde', () => {
    const green = restoration({
      ...data,
      mainRuns: mainRuns.slice(0, 4),
    });

    expect(green.main.open).toBeNull();
  });
});

describe('ciDuration', () => {
  it('mede só runs concluídos da janela e conta as falhas', () => {
    const result = ciDuration(data);

    expect(result.weekly).toEqual([2, 7, null]);
    expect(result.overall).toEqual({
      count: 3,
      median: 4,
      p90: 10,
      average: 16 / 3,
    });
    expect(result.failed).toBe(1);
  });
});

describe('firstReview', () => {
  it('mede da criação à primeira revisão e conta o PR sem revisão', () => {
    const result = firstReview(data);

    expect(result.weekly).toEqual([2, null, null]);
    expect(result.overall.median).toBe(2);
    expect(result.reviewed).toBe(1);
    expect(result.withoutReview).toBe(4);
    expect(result.total).toBe(5);
  });
});

describe('activity', () => {
  it('conta PRs e issues abertos, PRs mesclados e issues fechadas por semana', () => {
    expect(activity(data)).toEqual({
      pullRequestsOpened: [2, 2, 1],
      pullRequestsMerged: [1, 3, 0],
      issuesOpened: [2, 2, 1],
      issuesClosed: [2, 1, 0],
    });
  });
});

describe('flow', () => {
  const result = flow(data);

  it('mede o cycle time pelo PR que fechou a issue e o lead time do pedido', () => {
    expect(result.cycleWeekly).toEqual([12, null, null]);
    expect(result.cycleOverall).toMatchObject({ count: 1, median: 12 });
    expect(result.leadWeekly).toEqual([30, 6, null]);
    expect(result.leadOverall).toMatchObject({ count: 3, median: 24 });
  });

  it('conta os PRs abertos no fim de cada semana e agora', () => {
    expect(result.wipWeekly).toEqual([1, 0, 1]);
  });

  it('limita o cycle time ao lead time quando o trabalho começou antes da issue', () => {
    const early = flow({
      ...data,
      pullRequests: [
        pr(1, {
          mergedAt: '2026-11-24T12:00:00Z',
          firstCommitAt: '2026-11-01T00:00:00Z',
          closes: [10],
        }),
      ],
    });

    expect(early.cycleOverall.median).toBe(36);
  });
});

describe('sonarSummary', () => {
  const sonar = {
    gate: 'OK',
    failedConditions: [],
    measures: { coverage: 92 },
    coverageHistory: [
      { at: '2026-12-02T10:00:00+0000', value: 92 },
      { at: '2026-11-25T10:00:00+0000', value: 90 },
    ],
  };

  it('leva a última cobertura registrada até o fim de cada semana', () => {
    const summary = sonarSummary(sonar, weeks);

    expect(summary.coverageWeekly).toEqual([90, 92, 92]);
    expect(summary.gate).toBe('OK');
  });

  it('deixa a semana sem registro anterior como nula', () => {
    expect(
      sonarSummary({ ...sonar, coverageHistory: [] }, weeks),
    ).toMatchObject({ coverageWeekly: [null, null, null] });
  });

  it('repassa a falha da consulta e aceita a ausência do SonarCloud', () => {
    expect(sonarSummary({ error: 'fora do ar' }, weeks)).toEqual({
      error: 'fora do ar',
    });
    expect(sonarSummary(null, weeks)).toBeNull();
  });
});

describe('calculateMetrics', () => {
  it('reúne todas as métricas da janela', () => {
    const metrics = calculateMetrics(data);

    expect(Object.keys(metrics)).toEqual([
      'weeks',
      'delivery',
      'leadTime',
      'failures',
      'restoration',
      'ci',
      'review',
      'activity',
      'flow',
      'quality',
      'survey',
    ]);
    expect(metrics.quality).toBeNull();
    expect(metrics.survey.count).toBe(0);
  });
});
