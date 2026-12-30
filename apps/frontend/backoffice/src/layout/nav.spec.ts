import {
  ANY_SESSION,
  allowsRoute,
  buildNav,
  buildNavWithoutWorkspace,
  isWorkspaceFreeRoute,
  type NavItem,
  navItems,
  PLATFORM_ADMIN_ONLY,
} from './nav';
import { SAMPLE_NAV } from './nav-test-data';

const names = (nav: NavItem[]) =>
  nav.map((item) =>
    item.kind === 'group'
      ? `${item.name}[${item.items.map((link) => link.name).join(',')}]`
      : item.name,
  );

const PERMISSION_CATALOG: readonly string[] = [
  'workspace:manage',
  'roles:manage',
  'members:manage',
  'boards:read',
  'boards:create',
  'boards:update',
  'boards:delete',
  'processes:read',
  'processes:create',
  'processes:update',
  'processes:publish',
  'executions:read',
  'executions:start',
  'executions:manage',
  'executions:migrate',
  'tasks:read',
  'tasks:assign',
  'tasks:complete',
];

function allLinks(items: readonly NavItem[]) {
  return items.flatMap((item) => {
    if (item.kind === 'link') {
      return [item];
    }
    return item.kind === 'group' ? item.items : [];
  });
}

describe('navItems', () => {
  it('dá a todo item do menu uma permissão do catálogo do access, ANY_SESSION ou PLATFORM_ADMIN_ONLY', () => {
    const allowed = [...PERMISSION_CATALOG, ANY_SESSION, PLATFORM_ADMIN_ONLY];
    const invalid = allLinks(navItems)
      .filter((link) => !allowed.includes(link.permission as string))
      .map((link) => link.href);

    expect(invalid).toEqual([]);
  });

  it('libera só o Início e os Espaços de trabalho a qualquer sessão', () => {
    const open = allLinks(navItems)
      .filter((link) => link.permission === ANY_SESSION)
      .map((link) => link.href);

    expect(open).toEqual(['/', '/administracao/espacos']);
  });

  it('marca o grupo Quadro como beta', () => {
    const board = navItems.find(
      (item) => item.kind === 'group' && item.name === 'Quadro',
    );
    expect(board).toMatchObject({ badge: { text: 'Beta', color: 'info' } });
  });
  it('põe a rota do quadro e as automações como filhos do grupo Quadro', () => {
    const board = navItems.find(
      (item) => item.kind === 'group' && item.name === 'Quadro',
    );
    expect(
      board?.kind === 'group' && board.items.map((item) => item.href),
    ).toEqual(['/quadro', '/quadro/automacoes']);
  });
  it('libera o Quadro e as automações só a quem lê quadros', () => {
    const board = navItems.find(
      (item) => item.kind === 'group' && item.name === 'Quadro',
    );
    expect(
      board?.kind === 'group' && board.items.map((item) => item.permission),
    ).toEqual(['boards:read', 'boards:read']);
  });
  it('mostra o grupo Quadro a quem tem boards:read e o esconde de quem não tem', () => {
    const quadro = (nav: NavItem[]) =>
      nav.some((item) => item.kind === 'group' && item.name === 'Quadro');
    expect(quadro(buildNav(navItems, new Set(['boards:read'])))).toBe(true);
    expect(quadro(buildNav(navItems, new Set(['tasks:read'])))).toBe(false);
    expect(quadro(buildNav(navItems, new Set(), true))).toBe(true);
  });

  it('agrupa as rotas de processos em "Processos", marcado como beta, com o editor, as execuções, as tarefas e as intervenções como filhos', () => {
    const processes = navItems.find(
      (item) => item.kind === 'group' && item.name === 'Processos',
    );

    expect(processes).toMatchObject({
      badge: { text: 'Beta', color: 'info' },
      items: [
        { kind: 'link', name: 'Editor', href: '/processos' },
        {
          kind: 'link',
          name: 'Execuções',
          href: '/processos/execucao',
          permission: 'executions:read',
        },
        {
          kind: 'link',
          name: 'Minhas tarefas',
          href: '/processos/tarefas',
          permission: 'tasks:read',
        },
        {
          kind: 'link',
          name: 'Intervenções',
          href: '/processos/intervencoes',
          permission: 'executions:read',
        },
        {
          kind: 'link',
          name: 'Migração de execuções',
          href: '/processos/migracoes',
          permission: 'executions:migrate',
        },
      ],
    });
  });
  it('mostra a migração de execuções só a quem tem executions:migrate ou administra a plataforma', () => {
    const migrations = (nav: NavItem[]) =>
      nav
        .flatMap((item) => (item.kind === 'group' ? item.items : []))
        .some((link) => link.href === '/processos/migracoes');
    expect(migrations(buildNav(navItems, new Set(['executions:read'])))).toBe(
      false,
    );
    expect(
      migrations(buildNav(navItems, new Set(['executions:migrate']))),
    ).toBe(true);
    expect(migrations(buildNav(navItems, new Set(), true))).toBe(true);
  });
  it('recusa a rota de migração na URL direta a quem não tem executions:migrate', () => {
    const route = (permissions: string[]) =>
      allowsRoute({
        pathname: '/processos/migracoes',
        items: navItems,
        permissions: new Set(permissions),
        platformAdmin: false,
      });
    expect(route(['executions:read'])).toBe(false);
    expect(route(['executions:migrate'])).toBe(true);
  });

  it('libera o editor de processos só a quem lê processos', () => {
    const editor = (nav: NavItem[]) =>
      nav
        .flatMap((item) => (item.kind === 'group' ? item.items : []))
        .some((link) => link.href === '/processos');

    expect(editor(buildNav(navItems, new Set(['processes:read'])))).toBe(true);
    expect(editor(buildNav(navItems, new Set(['boards:read'])))).toBe(false);
    expect(editor(buildNav(navItems, new Set(), true))).toBe(true);
  });

  it('deixa as execuções e as tarefas no menu de quem não lê processos, mas vê execuções e tarefas', () => {
    const nav = buildNav(
      navItems,
      new Set(['boards:read', 'executions:read', 'tasks:read']),
    );
    const group = nav.find(
      (item) => item.kind === 'group' && item.name === 'Processos',
    );

    expect(group).toMatchObject({
      items: [
        { name: 'Execuções' },
        { name: 'Minhas tarefas' },
        { name: 'Intervenções' },
      ],
    });
  });

  it('mostra as execuções só a quem tem executions:read ou administra a plataforma', () => {
    const runs = (nav: NavItem[]) =>
      nav
        .flatMap((item) => (item.kind === 'group' ? item.items : []))
        .some((link) => link.href === '/processos/execucao');

    expect(runs(buildNav(navItems, new Set(['executions:read'])))).toBe(true);
    expect(runs(buildNav(navItems, new Set(['tasks:read'])))).toBe(false);
    expect(runs(buildNav(navItems, new Set(), true))).toBe(true);
  });

  it('mostra as intervenções só a quem tem executions:read ou administra a plataforma', () => {
    const incidents = (nav: NavItem[]) =>
      nav
        .flatMap((item) => (item.kind === 'group' ? item.items : []))
        .some((link) => link.href === '/processos/intervencoes');

    expect(incidents(buildNav(navItems, new Set(['executions:read'])))).toBe(
      true,
    );
    expect(incidents(buildNav(navItems, new Set(['tasks:read'])))).toBe(false);
    expect(incidents(buildNav(navItems, new Set(), true))).toBe(true);
  });

  it('mostra as tarefas só a quem tem tasks:read ou administra a plataforma', () => {
    const tasks = (nav: NavItem[]) =>
      nav
        .flatMap((item) => (item.kind === 'group' ? item.items : []))
        .some((link) => link.href === '/processos/tarefas');

    expect(tasks(buildNav(navItems, new Set(['tasks:read'])))).toBe(true);
    expect(tasks(buildNav(navItems, new Set(['boards:read'])))).toBe(false);
    expect(tasks(buildNav(navItems, new Set(), true))).toBe(true);
  });

  it('põe espaços de trabalho, conexões, parceiros, integrações e pessoas no grupo "Administração"', () => {
    const administration = navItems.find(
      (item) => item.kind === 'group' && item.name === 'Administração',
    );

    expect(administration).toMatchObject({
      items: [
        {
          kind: 'link',
          name: 'Espaços de trabalho',
          href: '/administracao/espacos',
          permission: ANY_SESSION,
        },
        {
          kind: 'link',
          name: 'Conexões',
          href: '/administracao/conexoes',
          permission: 'workspace:manage',
        },
        {
          kind: 'link',
          name: 'Parceiros',
          href: '/administracao/parceiros',
          permission: 'workspace:manage',
        },
        {
          kind: 'link',
          name: 'Integrações',
          href: '/administracao/integracoes',
          permission: 'workspace:manage',
        },
        {
          kind: 'link',
          name: 'Pessoas',
          href: '/administracao/pessoas',
          permission: PLATFORM_ADMIN_ONLY,
        },
      ],
    });
  });

  it('mostra as conexões só a quem tem workspace:manage ou administra a plataforma', () => {
    const connections = (nav: NavItem[]) =>
      nav
        .flatMap((item) => (item.kind === 'group' ? item.items : []))
        .some((link) => link.href === '/administracao/conexoes');

    expect(connections(buildNav(navItems, new Set(['workspace:manage'])))).toBe(
      true,
    );
    expect(connections(buildNav(navItems, new Set(['boards:read'])))).toBe(
      false,
    );
    expect(connections(buildNav(navItems, new Set(), true))).toBe(true);
  });

  it('mostra os parceiros só a quem tem workspace:manage ou administra a plataforma', () => {
    const partners = (nav: NavItem[]) =>
      nav
        .flatMap((item) => (item.kind === 'group' ? item.items : []))
        .map((link) => link.href)
        .includes('/administracao/parceiros');

    expect(partners(buildNav(navItems, new Set(['workspace:manage'])))).toBe(
      true,
    );
    expect(partners(buildNav(navItems, new Set(['processes:read'])))).toBe(
      false,
    );
    expect(partners(buildNav(navItems, new Set(), true))).toBe(true);
  });

  it('não repete como link solto a rota que já é filha de um grupo', () => {
    const looseLinks = navItems.flatMap((item) =>
      item.kind === 'link' ? [item.href] : [],
    );

    expect(looseLinks).toEqual(['/']);
  });
});

describe('buildNav', () => {
  it('mantém os itens liberados e os que não exigem permissão', () => {
    const nav = buildNav(
      SAMPLE_NAV,
      new Set(['quotes:read', 'operations:read']),
    );

    expect(names(nav)).toEqual([
      'Comercial',
      'Cotações',
      'Operação',
      'Ocorrências[Abertas,Relatórios]',
    ]);
  });

  it('tira o item sem permissão e o título que ficou sem itens', () => {
    const nav = buildNav(SAMPLE_NAV, new Set(['operations:read']));

    expect(names(nav)).toEqual(['Operação', 'Ocorrências[Abertas,Relatórios]']);
  });

  it('mostra o menu inteiro para quem administra a plataforma', () => {
    const nav = buildNav(SAMPLE_NAV, new Set(), true);

    expect(names(nav)).toEqual([
      'Comercial',
      'Cotações',
      'Operação',
      'Ocorrências[Abertas,Relatórios]',
    ]);
  });

  it('tira do grupo os filhos sem permissão', () => {
    const nav = buildNav(SAMPLE_NAV, new Set());

    expect(names(nav)).toEqual(['Operação', 'Ocorrências[Relatórios]']);
  });

  it('some com o grupo que ficou sem filhos', () => {
    const onlyRestricted: NavItem[] = [
      { kind: 'title', name: 'Admin' },
      {
        kind: 'group',
        name: 'Usuários',
        items: [
          {
            kind: 'link',
            name: 'Lista',
            href: '/usuarios',
            permission: 'users:read',
          },
        ],
      },
    ];

    expect(buildNav(onlyRestricted, new Set())).toEqual([]);
  });

  it('mantém o ícone e o selo do grupo que perdeu um filho', () => {
    const group: NavItem = {
      kind: 'group',
      name: 'Ocorrências',
      icon: ['512 512', '<path />'],
      badge: { text: 'Beta', color: 'info' },
      items: [
        {
          kind: 'link',
          name: 'Abertas',
          href: '/ocorrencias',
          permission: 'operations:read',
        },
        {
          kind: 'link',
          name: 'Relatórios',
          href: '/ocorrencias/relatorios',
          permission: ANY_SESSION,
        },
      ],
    };

    expect(buildNav([group], new Set())).toEqual([
      { ...group, items: [group.items[1]] },
    ]);
  });
});

function namesOf(items: readonly NavItem[]): string[] {
  return items.flatMap((item) =>
    item.kind === 'group' ? item.items.map((link) => link.name) : [item.name],
  );
}

describe('buildNavWithoutWorkspace', () => {
  it('deixa só as telas que não são de um espaço', () => {
    expect(namesOf(buildNavWithoutWorkspace(navItems))).toEqual([
      'Início',
      'Espaços de trabalho',
    ]);
  });

  it('soma Pessoas para quem administra, sem as telas de um espaço', () => {
    expect(namesOf(buildNavWithoutWorkspace(navItems, true))).toEqual([
      'Início',
      'Espaços de trabalho',
      'Pessoas',
    ]);
  });
});

describe('buildNavWithoutWorkspace com link solto de um espaço', () => {
  it('tira o link, mesmo de quem administra a plataforma', () => {
    const items: readonly NavItem[] = [
      {
        kind: 'link',
        name: 'Relatórios',
        href: '/r',
        permission: 'boards:read',
      },
      { kind: 'link', name: 'Início', href: '/', permission: ANY_SESSION },
    ];

    expect(namesOf(buildNavWithoutWorkspace(items, true))).toEqual(['Início']);
  });
});

describe('isWorkspaceFreeRoute', () => {
  it.each([
    '/',
    '/perfil',
    '/administracao/espacos',
    '/administracao/espacos/espaco',
    '/administracao/pessoas',
  ])('%s abre sem espaço', (pathname) => {
    expect(isWorkspaceFreeRoute(pathname)).toBe(true);
  });

  it.each([
    '/quadro',
    '/quadro/automacoes',
    '/processos',
    '/processos/execucao',
    '/processos/tarefas',
    '/administracao/conexoes',
    '/administracao/integracoes',
  ])('%s é de um espaço', (pathname) => {
    expect(isWorkspaceFreeRoute(pathname)).toBe(false);
  });
});
