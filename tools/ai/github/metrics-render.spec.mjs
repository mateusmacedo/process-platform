import { describe, expect, it } from 'vitest';

import { calculateMetrics } from './metrics-calculate.mjs';
import {
  REPORT_MAX_LENGTH,
  REPORT_TITLE,
  renderReport,
} from './metrics-render.mjs';
import { lastWeeks } from './metrics-time.mjs';

const NOW = new Date('2026-12-08T12:00:00Z');

function pr(number, overrides = {}) {
  return {
    number,
    title: `feat(x): [GH-${number}] work`,
    branch: `feat/GH-${number}-work`,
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
    ...overrides,
  };
}

const SONAR = {
  gate: 'ERROR',
  failedConditions: ['new_coverage'],
  measures: { coverage: 92.5, bugs: 1, ncloc: 1000 },
  coverageHistory: [{ at: '2026-12-02T10:00:00Z', value: 92.5 }],
};

function dataFor(weekCount, overrides = {}) {
  return {
    now: NOW,
    weeks: lastWeeks(NOW, weekCount),
    pullRequests: [
      pr(1, {
        mergedAt: '2026-12-02T12:00:00Z',
        firstCommitAt: '2026-12-01T12:00:00Z',
        firstReviewAt: '2026-12-01T02:00:00Z',
        mergeCommit: 'b',
        closes: [10],
      }),
      pr(2, {
        title: 'fix(x): [GH-2] correction',
        mergedAt: '2026-12-03T12:00:00Z',
        firstCommitAt: '2026-12-03T00:00:00Z',
      }),
    ],
    issues: [
      {
        number: 10,
        createdAt: '2026-12-01T00:00:00Z',
        closedAt: '2026-12-02T12:00:00Z',
        labels: ['Feature'],
        type: 'Feature',
      },
      {
        number: 31,
        createdAt: '2026-12-05T00:00:00Z',
        closedAt: null,
        labels: ['Bug'],
        type: 'Bug',
      },
    ],
    releases: [{ tag: 'v1', publishedAt: '2026-12-04T00:00:00Z' }],
    mainRuns: [
      {
        commit: 'b',
        createdAt: '2026-12-02T12:30:00Z',
        updatedAt: '2026-12-02T12:40:00Z',
        conclusion: 'FAILURE',
      },
      {
        commit: 'e',
        createdAt: '2026-12-07T12:00:00Z',
        updatedAt: '2026-12-07T12:10:00Z',
        conclusion: 'FAILURE',
      },
    ],
    ciRuns: [
      {
        commit: null,
        createdAt: '2026-12-02T10:00:00Z',
        updatedAt: '2026-12-02T10:05:00Z',
        conclusion: 'SUCCESS',
      },
    ],
    sonar: SONAR,
    survey: [],
    ...overrides,
  };
}

function report(weekCount = 12, overrides = {}) {
  return renderReport(calculateMetrics(dataFor(weekCount, overrides)), NOW);
}

describe('renderReport', () => {
  it('traz o título, a janela e as seções de cada referência', () => {
    const text = report();

    expect(text.startsWith(`# ${REPORT_TITLE}\n`)).toBe(true);
    expect(text).toContain('Atualizado em 2026-12-08T12:00:00.000Z');
    expect(text).toContain('Janela de 12 semanas, de 2026-09-21 a 2026-12-13.');
    for (const section of [
      '## Resumo',
      '## DORA',
      '## DevEx',
      '## SPACE',
      '## Dados por semana',
      '## Limites',
    ]) {
      expect(text).toContain(section);
    }
  });

  it('diz a fonte e a fórmula de cada uma das dez métricas', () => {
    const text = report();

    expect(text.match(/\*\*Fonte\*\*/g)).toHaveLength(10);
    expect(text.match(/\*\*Fórmula\*\*/g)).toHaveLength(10);
  });

  it('desenha os gráficos xychart-beta e não deixa valor inválido no texto', () => {
    const text = report();

    expect(text.match(/```mermaid/g)).toHaveLength(9);
    expect(text).not.toMatch(/NaN|undefined|null/);
  });

  it('resume a janela com merges, releases, falha de mudança e quality gate', () => {
    const text = report();

    expect(text).toContain('| Merges na `main` | 2 |');
    expect(text).toContain('| Releases | 1 |');
    expect(text).toContain('| Lead time de mudança (mediana) | 18 h |');
    expect(text).toContain('| Taxa de falha de mudança | 50 % (1 de 2) |');
    expect(text).toContain('| Quality gate do SonarCloud | ERROR |');
    expect(text).toContain('Na janela: 50 %, 1 de 2 merges (#1).');
  });

  it('mostra o que segue aberto na restauração', () => {
    const text = report();

    expect(text).toContain('| Issues `Bug` | 0 | - | - | #31 |');
    expect(text).toContain('| `main` vermelha | 0 | - | - | desde 2026-12-02');
  });

  it('lista as condições do gate em falha e a cobertura', () => {
    const text = report();

    expect(text).toContain(
      'Quality gate: **ERROR** (condições em falha: new_coverage).',
    );
    expect(text).toContain('| Cobertura | 92.5 % |');
  });

  it('mantém o relatório abaixo do limite do corpo da issue, inclusive com 52 semanas', () => {
    expect(report(12).length).toBeLessThan(REPORT_MAX_LENGTH);
    expect(report(52).length).toBeLessThan(REPORT_MAX_LENGTH);
  });
});

describe('renderReport sem o SonarCloud', () => {
  it('explica a indisponibilidade quando a consulta falhou', () => {
    const text = report(12, {
      sonar: { error: 'sonarcloud.io respondeu 503' },
    });

    expect(text).toContain(
      'SonarCloud indisponível nesta execução (sonarcloud.io respondeu 503)',
    );
    expect(text).toContain('| Quality gate do SonarCloud | indisponível |');
  });

  it('aceita a consulta ausente', () => {
    const text = report(12, { sonar: null });

    expect(text).toContain('(sem consulta)');
    expect(text).toContain('| Quality gate do SonarCloud | - |');
  });
});

describe('renderReport com a pesquisa de percepção', () => {
  const answer = (createdAt, comment) => ({
    createdAt,
    satisfaction: 4,
    cognitiveLoad: 2,
    flow: 5,
    comment,
  });

  it('mostra a média de cada pergunta e os comentários', () => {
    const text = report(12, {
      survey: [answer('2026-12-02T00:00:00Z', 'ajudou muito')],
    });

    expect(text).toContain('Respostas na janela: 1.');
    expect(text).toContain(
      '| Satisfação (1 = muito insatisfeito, 5 = muito satisfeito) | 4 |',
    );
    expect(text).toContain('- ajudou muito');
  });

  it('avisa quando as respostas não têm comentário', () => {
    const text = report(12, { survey: [answer('2026-12-02T00:00:00Z', '')] });

    expect(text).toContain('Nenhum comentário na janela.');
  });

  it('indica como responder quando não há respostas', () => {
    expect(report()).toContain('Nenhuma resposta na janela.');
  });
});
