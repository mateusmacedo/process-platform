import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

import { describe, expect, it, vi } from 'vitest';

import { main, resolveCreation, validateIssue } from './issue-create.mjs';

const SCRIPT = fileURLToPath(new URL('./issue-create.mjs', import.meta.url));
const BODY =
  '## Contexto\n\nx\n\n## Escopo\n\ny\n\n## Critérios de aceite\n\nz\n';
const DELIVERY = '01 Quadro e cartões';
const NEXT_DELIVERY = '02 Modelagem e publicação';
const THEME = 'Processo e ferramentas';

function milestone(id, title, openIssues = 0) {
  return { id, title, issues: { totalCount: openIssues } };
}

const IDS = {
  viewer: { id: 'U_me' },
  repository: {
    id: 'R_repo',
    issueTypes: { nodes: [{ id: 'T_task', name: 'Task' }] },
    labels: {
      nodes: [
        { id: 'L_tooling', name: 'Tooling' },
        { id: 'L_area', name: 'area:tooling' },
      ],
    },
    milestones: { nodes: [milestone('M_01', DELIVERY)] },
  },
  user: { projectV2: { id: 'P_6' } },
};

const ROADMAP_IDS = {
  ...IDS,
  repository: {
    ...IDS.repository,
    milestones: {
      nodes: [
        milestone('M_01', DELIVERY, 3),
        milestone('M_02', NEXT_DELIVERY),
        milestone('M_theme', THEME, 5),
      ],
    },
  },
};

const ARGS = [
  '--title',
  'Scripts de criação',
  '--body-file',
  'corpo.md',
  '--type',
  'Tooling',
  '--area',
  'area:tooling',
  '--milestone',
  '01 Quadro e cartões',
  '--priority',
  'P1',
  '--estimate',
  '5',
];

function fakeDeps(overrides = {}) {
  const output = { log: [], error: [] };
  const github = {
    creationIds: vi.fn(() => IDS),
    issueNodeId: vi.fn((number) => `I_${number}`),
    readIssue: vi.fn((number) => ({
      id: `I_${number}`,
      milestone: { title: DELIVERY },
    })),
    createIssue: vi.fn(() => ({
      id: 'I_new',
      number: 30,
      url: 'https://github.com/mateusmacedo/process-platform/issues/30',
      projectItems: { nodes: [{ id: 'ITEM', project: { id: 'P_6' } }] },
    })),
    addProjectItem: vi.fn(() => 'ITEM_ADDED'),
    setProjectFields: vi.fn(),
    setIssueStatus: vi.fn(),
    addBlockedBy: vi.fn(),
    ...overrides,
  };
  return {
    output,
    github,
    deps: {
      github,
      readFile: vi.fn(() => BODY),
      log: (text) => output.log.push(text),
      error: (text) => output.error.push(text),
    },
  };
}

describe('validateIssue', () => {
  it('acusa cada campo obrigatório que falta', () => {
    const problems = validateIssue(
      { status: 'Todo', area: ['tooling'], parent: 'x', 'blocked-by': ['0'] },
      '## Contexto\n',
    );
    expect(problems).toEqual([
      'falta --title',
      expect.stringContaining('--type deve ser'),
      expect.stringContaining('falta --milestone'),
      expect.stringContaining('--priority deve ser'),
      expect.stringContaining('--estimate deve ser'),
      '--area tooling não começa com `area:`',
      '--parent deve ser o número de uma issue',
      '--blocked-by 0 deve ser o número de uma issue',
      'o corpo não tem a seção `## Escopo`',
      'o corpo não tem a seção `## Critérios de aceite`',
    ]);
  });

  it('acusa a falta de área, de corpo e de status válido', () => {
    expect(validateIssue({ status: 'Feito' }, null)).toEqual(
      expect.arrayContaining([
        expect.stringContaining('--status deve ser'),
        'falta ao menos um --area (`area:<área>`)',
        'falta --body-file (arquivo com o corpo da issue)',
      ]),
    );
  });
});

describe('resolveCreation', () => {
  it('acusa issue type, milestone, Project e labels que não existem', () => {
    const { problems } = resolveCreation(
      {
        viewer: { id: 'U' },
        repository: {
          id: 'R',
          issueTypes: { nodes: [] },
          labels: { nodes: [] },
          milestones: { nodes: [] },
        },
        user: null,
      },
      { type: 'Bug', area: ['area:x'], milestone: '99 Nada', title: 't' },
    );
    expect(problems).toEqual([
      'o issue type Bug não existe',
      'a milestone "99 Nada" não existe ou está fechada',
      'o Project 6 não foi encontrado',
      'a label Bug não existe em mateusmacedo/process-platform',
      'a label area:x não existe em mateusmacedo/process-platform',
    ]);
  });
});

describe('main', () => {
  it('cria a issue completa numa mutation e termina pelo Project e pelas relações', () => {
    const { deps, github, output } = fakeDeps();
    const code = main(
      [
        ...ARGS,
        '--status',
        'In Progress',
        '--parent',
        '3',
        '--blocked-by',
        '4',
      ],
      deps,
    );
    expect(code).toBe(0);
    expect(github.createIssue).toHaveBeenCalledWith({
      repositoryId: 'R_repo',
      title: 'Scripts de criação',
      assigneeIds: ['U_me'],
      labelIds: ['L_tooling', 'L_area'],
      milestoneId: 'M_01',
      issueTypeId: 'T_task',
      projectV2Ids: ['P_6'],
      parentIssueId: 'I_3',
      body: BODY,
    });
    expect(github.setProjectFields).toHaveBeenCalledWith('ITEM', {
      Status: 'In Progress',
      Priority: 'P1',
      Estimate: 5,
    });
    expect(github.setIssueStatus).toHaveBeenCalledWith('I_new', 'In progress');
    expect(github.addBlockedBy).toHaveBeenCalledWith('I_new', 'I_4');
    expect(output.log[0]).toContain('Issue #30 criada');
    expect(output.log[0]).toContain('mãe: #3; bloqueada por: #4');
  });

  it('adiciona ao Project quando a criação não devolve o item', () => {
    const { deps, github } = fakeDeps({
      createIssue: vi.fn(() => ({
        id: 'I_new',
        number: 31,
        url: 'u',
        projectItems: { nodes: [] },
      })),
    });
    expect(main(ARGS, deps)).toBe(0);
    expect(github.addProjectItem).toHaveBeenCalledWith('I_new');
    expect(github.setProjectFields).toHaveBeenCalledWith(
      'ITEM_ADDED',
      expect.objectContaining({ Status: 'Todo' }),
    );
  });

  it('no --dry-run confere tudo sem criar', () => {
    const { deps, github, output } = fakeDeps();
    expect(main([...ARGS, '--dry-run'], deps)).toBe(0);
    expect(github.createIssue).not.toHaveBeenCalled();
    expect(output.log[0]).toContain('Tudo certo para criar');
  });

  it('recusa sem criar quando falta campo ou o corpo não abre', () => {
    const { deps, github, output } = fakeDeps();
    deps.readFile = vi.fn(() => {
      throw new Error('ENOENT');
    });
    expect(main(ARGS, deps)).toBe(2);
    expect(output.error[0]).toContain(
      'não foi possível ler --body-file: ENOENT',
    );
    expect(github.creationIds).not.toHaveBeenCalled();
  });

  it('recusa quando o GitHub não tem a milestone pedida', () => {
    const { deps, output } = fakeDeps();
    const args = ARGS.map((arg) =>
      arg === '01 Quadro e cartões' ? '99 X' : arg,
    );
    expect(main(args, deps)).toBe(2);
    expect(output.error[0]).toContain('a milestone "99 X" não existe');
  });

  it('relata a falha ao consultar ou criar', () => {
    const offline = fakeDeps({
      creationIds: vi.fn(() => {
        throw new Error('sem rede');
      }),
    });
    expect(main(ARGS, offline.deps)).toBe(1);
    expect(offline.output.error[0]).toBe('A issue não foi criada: sem rede');

    const refused = fakeDeps({
      createIssue: vi.fn(() => {
        throw new Error('recusado');
      }),
    });
    expect(main(ARGS, refused.deps)).toBe(1);
    expect(refused.output.error[0]).toBe('A issue não foi criada: recusado');
  });

  it('diz o que ficou por fazer quando a criação passa e o resto falha', () => {
    const { deps, output } = fakeDeps({
      setProjectFields: vi.fn(() => {
        throw new Error('sem o campo Priority');
      }),
    });
    expect(main(ARGS, deps)).toBe(1);
    expect(output.error[0]).toContain('A issue #30 foi criada');
    expect(output.error[0]).toContain('sem o campo Priority');
  });

  it('mostra a ajuda e o erro de uso', () => {
    const { deps, output } = fakeDeps();
    expect(main(['--help'], deps)).toBe(0);
    expect(output.log[0]).toContain(
      'Uso: node tools/ai/github/issue-create.mjs',
    );
    expect(main(['--desconhecida'], deps)).toBe(2);
    expect(output.error[0]).toContain('--desconhecida');
  });
});

describe('main: uma entrega por vez e a milestone da issue mãe', () => {
  const inMilestone = (title, ...extra) => [
    ...ARGS.map((arg) => (arg === DELIVERY ? title : arg)),
    ...extra,
  ];
  const roadmapDeps = (overrides) =>
    fakeDeps({ creationIds: vi.fn(() => ROADMAP_IDS), ...overrides });

  it.each([[[]], [['--dry-run']]])(
    'recusa a entrega nova enquanto outra tem issue aberta (%j)',
    (mode) => {
      const { deps, github, output } = roadmapDeps();
      expect(main(inMilestone(NEXT_DELIVERY, ...mode), deps)).toBe(2);
      expect(output.error[0]).toContain(
        `a entrega "${DELIVERY}" ainda tem issue aberta`,
      );
      expect(output.error[0]).toContain(`use --milestone "${DELIVERY}"`);
      expect(github.createIssue).not.toHaveBeenCalled();
      expect(output.log).toEqual([]);
    },
  );

  it('aceita a issue na única entrega com issue aberta', () => {
    const { deps, github } = roadmapDeps();
    expect(main(inMilestone(DELIVERY), deps)).toBe(0);
    expect(github.createIssue).toHaveBeenCalledWith(
      expect.objectContaining({ milestoneId: 'M_01' }),
    );
  });

  it('libera a milestone de tema com uma entrega aberta', () => {
    const { deps, github } = roadmapDeps();
    expect(main(inMilestone(THEME), deps)).toBe(0);
    expect(github.createIssue).toHaveBeenCalledWith(
      expect.objectContaining({ milestoneId: 'M_theme' }),
    );
  });

  it('aceita a sub-issue na mesma milestone da mãe', () => {
    const { deps, github } = roadmapDeps();
    expect(main(inMilestone(DELIVERY, '--parent', '3'), deps)).toBe(0);
    expect(github.readIssue).toHaveBeenCalledWith(3);
    expect(github.createIssue).toHaveBeenCalledWith(
      expect.objectContaining({ milestoneId: 'M_01', parentIssueId: 'I_3' }),
    );
  });

  it.each([[[]], [['--dry-run']]])(
    'recusa a sub-issue em milestone diferente da mãe (%j)',
    (mode) => {
      const { deps, github, output } = roadmapDeps();
      expect(main(inMilestone(THEME, '--parent', '3', ...mode), deps)).toBe(2);
      expect(output.error[0]).toContain(
        `a #3 está em "${DELIVERY}", e não em "${THEME}"`,
      );
      expect(output.error[0]).toContain('ou tire o --parent');
      expect(github.createIssue).not.toHaveBeenCalled();
      expect(output.log).toEqual([]);
    },
  );

  it('recusa a sub-issue cuja mãe não tem milestone', () => {
    const { deps, github, output } = roadmapDeps({
      readIssue: vi.fn(() => ({ id: 'I_3', milestone: null })),
    });
    expect(main(inMilestone(THEME, '--parent', '3'), deps)).toBe(2);
    expect(output.error[0]).toContain('a issue mãe #3 não tem milestone');
    expect(github.createIssue).not.toHaveBeenCalled();
  });

  it('acusa juntas a parte em entrega própria e a milestone da mãe', () => {
    const { deps, output } = roadmapDeps();
    expect(main(inMilestone(NEXT_DELIVERY, '--parent', '3'), deps)).toBe(2);
    expect(output.error[0]).toContain('ainda tem issue aberta');
    expect(output.error[0]).toContain('a sub-issue fica na milestone');
  });
});

describe('CLI', () => {
  it('recusa pela linha de comando sem chamar o GitHub', () => {
    const result = spawnSync(process.execPath, [SCRIPT, '--title', 'x'], {
      encoding: 'utf8',
    });
    expect(result.status).toBe(2);
    expect(result.stderr).toContain('A issue não foi criada');
  });
});
