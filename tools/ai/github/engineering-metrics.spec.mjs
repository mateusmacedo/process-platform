import { describe, expect, it, vi } from 'vitest';

import { main, metricsDeps, USAGE } from './engineering-metrics.mjs';
import { REPORT_TITLE } from './metrics-render.mjs';

const NOW = new Date('2026-12-08T12:00:00Z');
const EMPTY_PAGE = { nodes: [], pageInfo: { hasNextPage: false } };

const CREATION_IDS = {
  repository: {
    id: 'R1',
    issueTypes: { nodes: [{ id: 'T1', name: 'Task' }] },
    labels: {
      nodes: [
        { id: 'L1', name: 'Docs' },
        { id: 'L2', name: 'area:ci' },
      ],
    },
    milestones: {
      nodes: [
        { id: 'M1', title: '02 Modelagem', dueOn: '2026-12-12T00:00:00Z' },
      ],
    },
  },
  user: { id: 'U1' },
};

function fakeGithub({
  existing = null,
  pinFails = false,
  failQuery = null,
} = {}) {
  const handlers = {
    'pullRequests(first:50': () => ({
      repository: { pullRequests: EMPTY_PAGE },
    }),
    'issues(first:100': () => ({ repository: { issues: EMPTY_PAGE } }),
    'history(first:100': () => ({ repository: { ref: null } }),
    'releases(first:100': () => ({ repository: { releases: { nodes: [] } } }),
    'search(query': ({ search }) => ({
      search: {
        nodes: search.includes(REPORT_TITLE) && existing ? [existing] : [],
      },
    }),
    'issueTypes(first': () => CREATION_IDS,
    'createIssue(input': () => ({
      createIssue: { issue: { id: 'I9', number: 40, url: 'https://issue/40' } },
    }),
    'updateIssue(input': () => ({ updateIssue: { issue: { id: 'I1' } } }),
    'pinIssue(input': () => {
      if (pinFails) throw new Error('forbidden');
      return { pinIssue: { issue: { id: 'I9' } } };
    },
  };
  return {
    graphql: vi.fn((query, variables) => {
      if (failQuery && query.includes(failQuery)) throw new Error('gh falhou');
      const key = Object.keys(handlers).find((part) => query.includes(part));
      return handlers[key](variables);
    }),
  };
}

function fakeDeps(options = {}) {
  const output = { log: [], error: [], summary: [] };
  return {
    output,
    deps: {
      github: fakeGithub(options),
      fetchJson: vi.fn(async () => {
        throw new Error('sem rede');
      }),
      now: () => NOW,
      readFile: vi.fn(() => 'sonar.projectKey=key_1\n'),
      log: (text) => output.log.push(text),
      error: (text) => output.error.push(text),
      summary: (text) => output.summary.push(text),
      reportLimit: options.reportLimit,
    },
  };
}

const mutationsOf = (deps) =>
  deps.github.graphql.mock.calls
    .map(([query]) => query)
    .filter((query) => query.startsWith('mutation'));

describe('main: uso', () => {
  it('mostra o uso com --help', async () => {
    const { deps, output } = fakeDeps();

    expect(await main(['--help'], deps)).toBe(0);
    expect(output.log).toEqual([USAGE]);
  });

  it('recusa opção desconhecida com o uso', async () => {
    const { deps, output } = fakeDeps();

    expect(await main(['--nada'], deps)).toBe(2);
    expect(output.error[0]).toContain(
      'Uso: node tools/ai/github/engineering-metrics.mjs',
    );
  });

  it.each(['0', '53', 'abc', '1.5'])('recusa --weeks %s', async (weeks) => {
    const { deps, output } = fakeDeps();

    expect(await main(['--weeks', weeks], deps)).toBe(2);
    expect(output.error[0]).toContain('--weeks deve ser um inteiro de 1 a 52');
  });
});

describe('main: --dry-run', () => {
  it('imprime o relatório e o põe no resumo do run sem tocar em issue', async () => {
    const { deps, output } = fakeDeps();

    expect(await main(['--dry-run', '--weeks', '4'], deps)).toBe(0);

    expect(output.log[0]).toContain(`# ${REPORT_TITLE}`);
    expect(output.log[0]).toContain('Janela de 4 semanas');
    expect(output.summary).toEqual(output.log);
    expect(mutationsOf(deps)).toEqual([]);
    expect(deps.readFile).toHaveBeenCalledWith(
      expect.stringMatching(/sonar-project\.properties$/),
    );
  });
});

describe('main: publicação', () => {
  it('atualiza a issue fixada que já existe', async () => {
    const existing = {
      id: 'I1',
      number: 31,
      title: REPORT_TITLE,
      url: 'https://issue/31',
    };
    const { deps, output } = fakeDeps({ existing });

    expect(await main([], deps)).toBe(0);

    expect(output.log).toEqual([
      'Relatório publicado na issue atualizada: https://issue/31',
    ]);
    expect(output.summary).toEqual(output.log);
    expect(mutationsOf(deps)).toHaveLength(1);
  });

  it('cria a issue completa e diz a milestone', async () => {
    const { deps, output } = fakeDeps();

    expect(await main([], deps)).toBe(0);

    expect(output.log[0]).toContain(
      'Relatório publicado na issue criada: https://issue/40',
    );
    expect(output.log[0]).toContain('Milestone: 02 Modelagem.');
    expect(output.log[0]).not.toContain('fixe pela interface');
  });

  it('avisa para fixar pela interface quando o token não pode fixar', async () => {
    const { deps, output } = fakeDeps({ pinFails: true });

    expect(await main([], deps)).toBe(0);

    expect(output.log[0]).toContain('fixe pela interface do GitHub');
  });
});

describe('main: falhas', () => {
  it('sai com 1 quando o GitHub falha', async () => {
    const { deps, output } = fakeDeps({ failQuery: 'pullRequests(first:50' });

    expect(await main([], deps)).toBe(1);
    expect(output.error[0]).toBe(
      'Falha ao gerar ou publicar o relatório: gh falhou',
    );
  });

  it('recusa o relatório maior que o corpo da issue aceita', async () => {
    const { deps, output } = fakeDeps({ reportLimit: 100 });

    expect(await main([], deps)).toBe(1);
    expect(output.error[0]).toContain('o corpo da issue aceita até 100');
    expect(mutationsOf(deps)).toEqual([]);
  });
});

describe('metricsDeps', () => {
  it('entrega o relógio e a leitura HTTP além das dependências padrão', () => {
    const deps = metricsDeps();

    expect(deps.now()).toBeInstanceOf(Date);
    expect(typeof deps.fetchJson).toBe('function');
    expect(typeof deps.github.graphql).toBe('function');
  });
});
