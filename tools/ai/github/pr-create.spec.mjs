import { describe, expect, it, vi } from 'vitest';

import { issueProblems, main, requestProblems } from './pr-create.mjs';

const ISSUE = {
  state: 'OPEN',
  labels: [{ name: 'Tooling' }, { name: 'area:tooling' }, { name: 'area:ci' }],
  milestone: { title: '01 Quadro e cartões' },
};

const ARGS = [
  '--issue',
  '21',
  '--title',
  'chore(workspace): [GH-21] add the creation scripts',
  '--body-file',
  'corpo.md',
];

function fakeDeps({
  issue = ISSUE,
  body = 'Closes #21\n',
  lint = [],
  fail,
} = {}) {
  const output = { log: [], error: [] };
  const gh = vi.fn((args) => {
    if (fail?.(args)) throw new Error(`falhou ${args[0]} ${args[1]}`);
    if (args[0] === 'issue') return JSON.stringify(issue);
    if (args[0] === 'repo') return 'main';
    return 'https://github.com/mateusmacedo/process-platform/pull/40';
  });
  const github = {
    gh,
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
  it('abre o PR com assignee, labels e milestone da issue e põe no Project', () => {
    const { deps, github, output } = fakeDeps();
    expect(main(ARGS, deps)).toBe(0);
    const createCall = github.gh.mock.calls.find(
      (call) => call[0][0] === 'pr',
    )[0];
    expect(createCall).toEqual([
      'pr',
      'create',
      '-R',
      'mateusmacedo/process-platform',
      '--assignee',
      '@me',
      '--base',
      'main',
      '--head',
      'chore/GH-21-creation-scripts',
      '--title',
      'chore(workspace): [GH-21] add the creation scripts',
      '--body-file',
      '-',
      '--label',
      'Tooling',
      '--label',
      'area:tooling',
      '--label',
      'area:ci',
      '--milestone',
      '01 Quadro e cartões',
    ]);
    expect(deps.lintHeader).toHaveBeenCalledWith(
      'chore(workspace): add the creation scripts',
    );
    const createOptions = github.gh.mock.calls.find(
      (call) => call[0][0] === 'pr',
    )[1];
    expect(createOptions).toEqual({ input: 'Closes #21\n' });
    expect(github.setProjectFields).toHaveBeenCalledWith('ITEM', {
      Status: 'In Progress',
    });
    expect(output.log[0]).toContain('PR criado');
  });

  it('respeita --base, --head e --draft', () => {
    const { deps, github } = fakeDeps();
    const args = [
      ...ARGS,
      '--base',
      'main',
      '--head',
      'chore/GH-21-x',
      '--draft',
    ];
    expect(main(args, deps)).toBe(0);
    const createCall = github.gh.mock.calls.find(
      (call) => call[0][0] === 'pr',
    )[0];
    expect(createCall).toContain('--draft');
    expect(createCall).toContain('chore/GH-21-x');
    expect(deps.run).not.toHaveBeenCalled();
  });

  it('no --dry-run confere sem criar', () => {
    const { deps, github, output } = fakeDeps();
    expect(main([...ARGS, '--dry-run'], deps)).toBe(0);
    expect(github.gh.mock.calls.some((call) => call[0][0] === 'pr')).toBe(
      false,
    );
    expect(output.log[0]).toContain('Tudo certo para abrir o PR da #21');
  });

  it('recusa sem criar quando a issue ou o pedido estão incompletos', () => {
    const { deps, output } = fakeDeps({
      issue: { state: 'OPEN', labels: [], milestone: null },
      body: 'sem fechamento',
    });
    expect(main(ARGS, deps)).toBe(2);
    expect(output.error[0]).toContain('O PR não foi criado:');
    expect(output.error[0]).toContain('não tem label de área');
    expect(output.error[0]).toContain('`Closes #21`');
  });

  it('recusa quando faltam argumentos', () => {
    const { deps, output } = fakeDeps();
    expect(main(['--title', ''], deps)).toBe(2);
    expect(output.error[0]).toContain('falta --issue');
    expect(output.error[0]).toContain('falta --body-file');
  });

  it('relata a falha ao ler a issue, ao criar ou ao pôr no Project', () => {
    const reading = fakeDeps({ fail: (args) => args[0] === 'issue' });
    expect(main(ARGS, reading.deps)).toBe(1);
    expect(reading.output.error[0]).toBe(
      'O PR não foi criado: falhou issue view',
    );

    const creating = fakeDeps({ fail: (args) => args[0] === 'pr' });
    expect(main(ARGS, creating.deps)).toBe(1);
    expect(creating.output.error[0]).toBe(
      'O PR não foi criado: falhou pr create',
    );

    const project = fakeDeps();
    project.github.addProjectItem.mockImplementation(() => {
      throw new Error('sem escopo project');
    });
    expect(main(ARGS, project.deps)).toBe(1);
    expect(project.output.error[0]).toContain('O PR foi criado');
  });

  it('mostra a ajuda e o erro de uso', () => {
    const { deps, output } = fakeDeps();
    expect(main(['--help'], deps)).toBe(0);
    expect(output.log[0]).toContain('Uso: node tools/ai/github/pr-create.mjs');
    expect(main(['--x'], deps)).toBe(2);
  });
});
