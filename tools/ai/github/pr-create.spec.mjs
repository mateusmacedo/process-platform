import { readFileSync } from 'node:fs';

import { describe, expect, it, vi } from 'vitest';

import { createGitHub } from './gh.mjs';
import {
  issueProblems,
  main,
  requestProblems,
  writeBodyFile,
} from './pr-create.mjs';

const ISSUE = {
  state: 'OPEN',
  labels: {
    nodes: [
      { id: 'L_tooling', name: 'Tooling' },
      { id: 'L_area_tooling', name: 'area:tooling' },
      { id: 'L_area_ci', name: 'area:ci' },
    ],
  },
  milestone: { id: 'M_01', title: '01 Quadro e cartões' },
};

const REPOSITORY = {
  viewer: { id: 'U_me' },
  repository: { id: 'R_repo', defaultBranchRef: { name: 'main' } },
};

const PROJECT = {
  user: {
    projectV2: {
      id: 'P_6',
      fields: {
        nodes: [
          {
            id: 'F_status',
            name: 'Status',
            options: [{ id: 'O_progress', name: 'In Progress' }],
          },
        ],
      },
    },
  },
};

const ARGS = [
  '--issue',
  '21',
  '--title',
  'chore(workspace): [GH-21] add the creation scripts',
  '--body-file',
  'corpo.md',
];

function fakeDeps({ issue = ISSUE, body = 'Closes #21\n', lint = [] } = {}) {
  const output = { log: [], error: [] };
  const github = {
    readIssue: vi.fn(() => issue),
    repositoryInfo: vi.fn(() => REPOSITORY),
    openPullRequest: vi.fn(
      () => 'https://github.com/mateusmacedo/process-platform/pull/40',
    ),
    readPullRequest: vi.fn(() => ({ id: 'PR_40' })),
    updatePullRequest: vi.fn(),
    addLabels: vi.fn(),
    addProjectItem: vi.fn(() => 'ITEM'),
    setProjectFields: vi.fn(),
  };
  return {
    output,
    github,
    deps: {
      github,
      run: vi.fn(() => ({
        status: 0,
        stdout: 'chore/GH-21-creation-scripts\n',
      })),
      lintHeader: vi.fn(() => lint),
      readFile: vi.fn(() => body),
      writeBodyFile: vi.fn(() => '/tmp/pr-create-teste/corpo.md'),
      log: (text) => output.log.push(text),
      error: (text) => output.error.push(text),
    },
  };
}

describe('issueProblems', () => {
  it('exige issue aberta com uma label de tipo, área e milestone', () => {
    expect(
      issueProblems(9, { state: 'CLOSED', labels: [], milestone: null }),
    ).toEqual([
      'a issue #9 está fechada',
      'a issue #9 precisa de exatamente uma label de tipo',
      'a issue #9 não tem label de área',
      'a issue #9 não tem milestone',
    ]);
  });
});

describe('requestProblems', () => {
  it('confere título, número da issue, Closes e branch', () => {
    expect(
      requestProblems(
        {
          number: 21,
          title: 'chore(workspace): [GH-4] add x',
          body: 'Closes #4',
          head: 'chore/GH-4-x',
        },
        () => ['subject-case'],
      ),
    ).toEqual([
      'o título é da GH-4, mas --issue é 21',
      'o título não passa no commitlint: subject-case',
      'o corpo não tem `Closes #21`',
      expect.stringContaining('a branch "chore/GH-4-x"'),
    ]);
  });

  it('acusa o título fora do formato sem chamar o commitlint', () => {
    const lint = vi.fn(() => []);
    expect(
      requestProblems(
        {
          number: 21,
          title: 'add x',
          body: 'Closes #21',
          head: 'chore/GH-21-x',
        },
        lint,
      ),
    ).toEqual([expect.stringContaining('o título não segue')]);
    expect(lint).not.toHaveBeenCalled();
  });
});

describe('main', () => {
  it('abre o PR pelo gh pr create e aplica título, milestone, labels e Project', () => {
    const { deps, github, output } = fakeDeps();
    expect(main(ARGS, deps)).toBe(0);
    expect(deps.writeBodyFile).toHaveBeenCalledWith('Closes #21\n');
    expect(github.openPullRequest).toHaveBeenCalledWith({
      base: 'main',
      head: 'chore/GH-21-creation-scripts',
      bodyFile: '/tmp/pr-create-teste/corpo.md',
      draft: false,
    });
    expect(github.readPullRequest).toHaveBeenCalledWith(40);
    expect(github.updatePullRequest).toHaveBeenCalledWith('PR_40', {
      title: 'chore(workspace): [GH-21] add the creation scripts',
      milestoneId: 'M_01',
    });
    expect(github.addLabels).toHaveBeenCalledWith('PR_40', [
      'L_tooling',
      'L_area_tooling',
      'L_area_ci',
    ]);
    expect(github.addProjectItem).toHaveBeenCalledWith('PR_40');
    expect(github.setProjectFields).toHaveBeenCalledWith('ITEM', {
      Status: 'In Progress',
    });
    expect(deps.lintHeader).toHaveBeenCalledWith(
      'chore(workspace): add the creation scripts',
    );
    expect(output.log[0]).toContain('PR #40 criado');
  });

  it('abre como rascunho com --draft e não aceita base nem head da entrada', () => {
    const { deps, github } = fakeDeps();
    expect(main([...ARGS, '--draft'], deps)).toBe(0);
    expect(github.openPullRequest).toHaveBeenCalledWith(
      expect.objectContaining({ draft: true }),
    );
    expect(main([...ARGS, '--base', 'release'], deps)).toBe(2);
    expect(main([...ARGS, '--head', 'outra'], deps)).toBe(2);
  });

  it('no --dry-run confere sem criar', () => {
    const { deps, github, output } = fakeDeps();
    expect(main([...ARGS, '--dry-run'], deps)).toBe(0);
    expect(github.openPullRequest).not.toHaveBeenCalled();
    expect(deps.writeBodyFile).not.toHaveBeenCalled();
    expect(output.log[0]).toContain('Tudo certo para abrir o PR da #21');
  });

  it('recusa sem criar quando a issue ou o pedido estão incompletos', () => {
    const { deps, github, output } = fakeDeps({
      issue: {
        state: 'OPEN',
        labels: { nodes: [] },
        milestone: null,
      },
      body: 'sem fechamento',
    });
    expect(main(ARGS, deps)).toBe(2);
    expect(output.error[0]).toContain('O PR não foi criado:');
    expect(output.error[0]).toContain('não tem label de área');
    expect(output.error[0]).toContain('`Closes #21`');
    expect(github.openPullRequest).not.toHaveBeenCalled();
  });

  it('recusa quando faltam argumentos', () => {
    const { deps, output } = fakeDeps();
    expect(main(['--title', ''], deps)).toBe(2);
    expect(output.error[0]).toContain('falta --issue');
    expect(output.error[0]).toContain('falta --body-file');
  });

  it('relata a falha ao ler a issue e ao criar o PR', () => {
    const reading = fakeDeps();
    reading.github.readIssue.mockImplementation(() => {
      throw new Error('#21 não existe');
    });
    expect(main(ARGS, reading.deps)).toBe(1);
    expect(reading.output.error[0]).toBe('O PR não foi criado: #21 não existe');

    const creating = fakeDeps();
    creating.github.openPullRequest.mockImplementation(() => {
      throw new Error('gh pr create falhou: sem branch no remoto');
    });
    expect(main(ARGS, creating.deps)).toBe(1);
    expect(creating.output.error[0]).toBe(
      'O PR não foi criado: gh pr create falhou: sem branch no remoto',
    );
  });

  it('diz como corrigir o título quando ele não é aplicado', () => {
    const { deps, github, output } = fakeDeps();
    github.updatePullRequest.mockImplementation(() => {
      throw new Error('sem permissão');
    });
    expect(main(ARGS, deps)).toBe(1);
    expect(output.error[0]).toContain('O PR #40 foi criado');
    expect(output.error[0]).toContain('título provisório');
    expect(output.error[0]).toContain(
      'Troque o título para "chore(workspace): [GH-21] add the creation scripts"',
    );
    expect(github.addLabels).not.toHaveBeenCalled();
  });

  it('diz o que faltou quando labels ou Project falham', () => {
    const { deps, github, output } = fakeDeps();
    github.addLabels.mockImplementation(() => {
      throw new Error('label sumiu');
    });
    expect(main(ARGS, deps)).toBe(1);
    expect(output.error[0]).toContain('faltou terminar: label sumiu');
  });

  it('mostra a ajuda e o erro de uso', () => {
    const { deps, output } = fakeDeps();
    expect(main(['--help'], deps)).toBe(0);
    expect(output.log[0]).toContain('Uso: node tools/ai/github/pr-create.mjs');
    expect(main(['--x'], deps)).toBe(2);
  });
});

describe('argumentos do gh', () => {
  it('nenhum argumento do gh leva título, corpo, labels ou milestone da entrada', () => {
    const calls = [];
    const responses = [
      ['issue(number', { repository: { issue: ISSUE } }],
      ['defaultBranchRef', REPOSITORY],
      ['pullRequest(number', { repository: { pullRequest: { id: 'PR_40' } } }],
      ['fields(first', PROJECT],
      [
        'addProjectV2ItemById',
        { addProjectV2ItemById: { item: { id: 'IT' } } },
      ],
    ];
    const github = createGitHub((bin, args, options) => {
      calls.push({ bin, args });
      if (args[0] === 'pr') {
        return {
          status: 0,
          stdout: 'https://github.com/o/r/pull/40\n',
          stderr: '',
        };
      }
      const { query } = JSON.parse(options.input);
      const data = responses.find(([key]) => query.includes(key))?.[1] ?? {};
      return { status: 0, stdout: JSON.stringify({ data }), stderr: '' };
    });
    const output = [];
    const deps = {
      github,
      run: () => ({ status: 0, stdout: 'chore/GH-21-creation-scripts\n' }),
      lintHeader: () => [],
      readFile: () => 'Closes #21\ncorpo livre do PR\n',
      writeBodyFile,
      log: (text) => output.push(text),
      error: (text) => output.push(text),
    };

    expect(main(ARGS, deps)).toBe(0);

    const ghArgs = calls
      .filter((call) => call.bin === 'gh')
      .map((call) => call.args);
    const joined = ghArgs.map((args) => args.join(' ')).join('\n');
    for (const value of [
      'add the creation scripts',
      'corpo livre',
      'area:tooling',
      'Tooling',
      '01 Quadro e cartões',
    ]) {
      expect(joined).not.toContain(value);
    }
    const create = ghArgs.find((args) => args[0] === 'pr');
    const bodyFile = create[create.indexOf('--body-file') + 1];
    expect(readFileSync(bodyFile, 'utf8')).toBe(
      'Closes #21\ncorpo livre do PR\n',
    );
    expect(ghArgs.filter((args) => args[0] === 'api')).toEqual(
      Array(ghArgs.length - 1).fill(['api', 'graphql', '--input', '-']),
    );
  });
});
