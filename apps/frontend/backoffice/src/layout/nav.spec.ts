import {
  activeHref,
  allowsRoute,
  buildNav,
  isActivePath,
  type NavItem,
  navItems,
} from './nav';

const items: NavItem[] = [
  { kind: 'title', name: 'Comercial' },
  {
    kind: 'link',
    name: 'Cotações',
    href: '/cotacoes',
    permission: 'quotes:read',
  },
  { kind: 'title', name: 'Operação' },
  {
    kind: 'group',
    name: 'Ocorrências',
    items: [
      {
        kind: 'link',
        name: 'Abertas',
        href: '/ocorrencias',
        permission: 'operations:read',
      },
      { kind: 'link', name: 'Relatórios', href: '/ocorrencias/relatorios' },
    ],
  },
  { kind: 'title', name: 'Sem itens' },
];

const names = (nav: NavItem[]) =>
  nav.map((item) =>
    item.kind === 'group'
      ? `${item.name}[${item.items.map((link) => link.name).join(',')}]`
      : item.name,
  );

describe('navItems', () => {
  it('marca o Quadro como beta', () => {
    const board = navItems.find(
      (item) => item.kind === 'link' && item.href === '/quadro',
    );
    expect(board).toMatchObject({ badge: { text: 'Beta', color: 'info' } });
  });

  it('libera o Quadro só a quem lê quadros', () => {
    const board = navItems.find(
      (item) => item.kind === 'link' && item.href === '/quadro',
    );

    expect(board).toMatchObject({ permission: 'boards:read' });
  });

  it('mostra o Quadro a quem tem boards:read e o esconde de quem não tem', () => {
    const quadro = (nav: NavItem[]) =>
      nav.some((item) => item.kind === 'link' && item.href === '/quadro');

    expect(quadro(buildNav(navItems, new Set(['boards:read'])))).toBe(true);
    expect(quadro(buildNav(navItems, new Set(['tasks:read'])))).toBe(false);
    expect(quadro(buildNav(navItems, new Set(), true))).toBe(true);
  });

  it('agrupa as rotas de processos em "Processos", marcado como beta, com o editor, as execuções e as tarefas como filhos', () => {
    const processes = navItems.find(
      (item) => item.kind === 'group' && item.name === 'Processos',
    );

    expect(processes).toMatchObject({
      badge: { text: 'Beta', color: 'info' },
      items: [
        { kind: 'link', name: 'Editor', href: '/processos' },
        { kind: 'link', name: 'Execuções', href: '/processos/execucao' },
        { kind: 'link', name: 'Tarefas', href: '/processos/tarefas' },
      ],
    });
  });

  it('põe a gestão de espaços de trabalho no grupo "Administração"', () => {
    const administration = navItems.find(
      (item) => item.kind === 'group' && item.name === 'Administração',
    );

    expect(administration).toMatchObject({
      items: [
        {
          kind: 'link',
          name: 'Espaços de trabalho',
          href: '/administracao/espacos',
        },
      ],
    });
  });

  it('não repete como link solto a rota que já é filha de um grupo', () => {
    const looseLinks = navItems.flatMap((item) =>
      item.kind === 'link' ? [item.href] : [],
    );

    expect(looseLinks).toEqual(['/', '/quadro']);
  });
});

describe('buildNav', () => {
  it('mantém os itens liberados e os que não exigem permissão', () => {
    const nav = buildNav(items, new Set(['quotes:read', 'operations:read']));

    expect(names(nav)).toEqual([
      'Comercial',
      'Cotações',
      'Operação',
      'Ocorrências[Abertas,Relatórios]',
    ]);
  });

  it('tira o item sem permissão e o título que ficou sem itens', () => {
    const nav = buildNav(items, new Set(['operations:read']));

    expect(names(nav)).toEqual(['Operação', 'Ocorrências[Abertas,Relatórios]']);
  });

  it('mostra o menu inteiro para quem administra a plataforma', () => {
    const nav = buildNav(items, new Set(), true);

    expect(names(nav)).toEqual([
      'Comercial',
      'Cotações',
      'Operação',
      'Ocorrências[Abertas,Relatórios]',
    ]);
  });

  it('tira do grupo os filhos sem permissão', () => {
    const nav = buildNav(items, new Set());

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
        { kind: 'link', name: 'Relatórios', href: '/ocorrencias/relatorios' },
      ],
    };

    expect(buildNav([group], new Set())).toEqual([
      { ...group, items: [group.items[1]] },
    ]);
  });
});

describe('isActivePath', () => {
  it('ativa a raiz só na raiz', () => {
    expect(isActivePath('/', '/')).toBe(true);
    expect(isActivePath('/cotacoes', '/')).toBe(false);
  });

  it('ativa o item na própria rota e nas rotas abaixo dela', () => {
    expect(isActivePath('/cotacoes', '/cotacoes')).toBe(true);
    expect(isActivePath('/cotacoes/42', '/cotacoes')).toBe(true);
  });

  it('não confunde rotas que só começam com o mesmo texto', () => {
    expect(isActivePath('/cotacoes-antigas', '/cotacoes')).toBe(false);
  });
});

describe('activeHref', () => {
  const active = (pathname: string, menu: readonly NavItem[] = items) =>
    activeHref({ pathname, items: menu });

  it('ativa o link solto na própria rota e nas rotas abaixo dela', () => {
    expect(active('/cotacoes')).toBe('/cotacoes');
    expect(active('/cotacoes/42')).toBe('/cotacoes');
  });

  it('ativa o filho do grupo na rota dele', () => {
    expect(active('/ocorrencias')).toBe('/ocorrencias');
  });

  it('entre dois filhos que casam com a rota, ativa só o de endereço mais específico', () => {
    expect(active('/ocorrencias/relatorios')).toBe('/ocorrencias/relatorios');
    expect(active('/ocorrencias/relatorios/2026')).toBe(
      '/ocorrencias/relatorios',
    );
  });

  it('escolhe o mais específico em qualquer ordem dos itens', () => {
    const reversed: NavItem[] = [
      { kind: 'link', name: 'Relatórios', href: '/ocorrencias/relatorios' },
      { kind: 'link', name: 'Abertas', href: '/ocorrencias' },
    ];

    expect(active('/ocorrencias/relatorios', reversed)).toBe(
      '/ocorrencias/relatorios',
    );
  });

  it('na rota abaixo do pai que não é a de outro filho, ativa o pai', () => {
    expect(active('/ocorrencias/42')).toBe('/ocorrencias');
  });

  it('não ativa nada na rota que nenhum item cobre, nem pelo título de seção', () => {
    expect(active('/sem-acesso')).toBeUndefined();
    expect(active('/')).toBeUndefined();
  });

  it('no menu do painel, ativa "Execuções" na rota das execuções e "Editor" na do editor', () => {
    expect(active('/processos/execucao', navItems)).toBe('/processos/execucao');
    expect(active('/processos', navItems)).toBe('/processos');
    expect(active('/', navItems)).toBe('/');
  });
});

describe('allowsRoute', () => {
  interface RouteCase {
    readonly pathname: string;
    readonly permissions?: readonly string[];
    readonly platformAdmin?: boolean;
    readonly menu?: readonly NavItem[];
  }

  const allows = (route: RouteCase) =>
    allowsRoute({
      pathname: route.pathname,
      items: route.menu ?? navItems,
      permissions: new Set(route.permissions ?? []),
      platformAdmin: route.platformAdmin ?? false,
    });

  it('abre o quadro a quem tem boards:read, também abaixo da rota', () => {
    expect(allows({ pathname: '/quadro', permissions: ['boards:read'] })).toBe(
      true,
    );
    expect(
      allows({ pathname: '/quadro/qualquer', permissions: ['boards:read'] }),
    ).toBe(true);
  });

  it('fecha o quadro a quem não tem boards:read', () => {
    expect(allows({ pathname: '/quadro' })).toBe(false);
    expect(
      allows({ pathname: '/quadro', permissions: ['boards:create'] }),
    ).toBe(false);
  });

  it('abre o quadro a quem administra a plataforma, mesmo sem a permissão', () => {
    expect(allows({ pathname: '/quadro', platformAdmin: true })).toBe(true);
  });

  it('deixa livres a rota de item sem permissão e a que nenhum item cobre', () => {
    expect(allows({ pathname: '/' })).toBe(true);
    expect(allows({ pathname: '/processos/tarefas' })).toBe(true);
    expect(allows({ pathname: '/sem-acesso' })).toBe(true);
  });

  it('vale a permissão do item mais específico que casa com a rota', () => {
    expect(
      allows({
        pathname: '/ocorrencias/relatorios',
        menu: items,
        permissions: [],
      }),
    ).toBe(true);
    expect(allows({ pathname: '/ocorrencias/42', menu: items })).toBe(false);
    expect(
      allows({
        pathname: '/ocorrencias/42',
        menu: items,
        permissions: ['operations:read'],
      }),
    ).toBe(true);
  });
});
