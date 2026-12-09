import { buildNav, type NavItem, navItems } from './nav';
import { SAMPLE_NAV } from './nav-test-data';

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

  it('libera o editor de processos só a quem lê processos', () => {
    const editor = (nav: NavItem[]) =>
      nav
        .flatMap((item) => (item.kind === 'group' ? item.items : []))
        .some((link) => link.href === '/processos');

    expect(editor(buildNav(navItems, new Set(['processes:read'])))).toBe(true);
    expect(editor(buildNav(navItems, new Set(['boards:read'])))).toBe(false);
    expect(editor(buildNav(navItems, new Set(), true))).toBe(true);
  });

  it('deixa as execuções e as tarefas no menu de quem não lê processos', () => {
    const nav = buildNav(navItems, new Set(['boards:read']));
    const group = nav.find(
      (item) => item.kind === 'group' && item.name === 'Processos',
    );

    expect(group).toMatchObject({
      items: [{ name: 'Execuções' }, { name: 'Tarefas' }],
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
        { kind: 'link', name: 'Relatórios', href: '/ocorrencias/relatorios' },
      ],
    };

    expect(buildNav([group], new Set())).toEqual([
      { ...group, items: [group.items[1]] },
    ]);
  });
});
