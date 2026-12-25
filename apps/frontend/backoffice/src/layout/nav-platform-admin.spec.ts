import { allowsRoute, buildNav, type NavItem, navItems } from './nav';

const PEOPLE = '/administracao/pessoas';

function peopleLink(nav: NavItem[]) {
  return nav
    .flatMap((item) => (item.kind === 'group' ? item.items : []))
    .find((link) => link.href === PEOPLE);
}

function opens(options: {
  readonly permissions?: readonly string[];
  readonly platformAdmin?: boolean;
}) {
  return allowsRoute({
    pathname: PEOPLE,
    items: navItems,
    permissions: new Set(options.permissions ?? []),
    platformAdmin: options.platformAdmin ?? false,
  });
}

describe('item Pessoas do menu', () => {
  it('aparece só para quem administra a plataforma', () => {
    expect(peopleLink(buildNav(navItems, new Set(), true))).toMatchObject({
      name: 'Pessoas',
    });
    expect(peopleLink(buildNav(navItems, new Set()))).toBeUndefined();
  });

  it('não aparece para quem tem todas as permissões do espaço sem administrar a plataforma', () => {
    const everything = new Set([
      'workspace:manage',
      'roles:manage',
      'members:manage',
      'boards:read',
      'processes:read',
      'executions:read',
      'tasks:read',
    ]);

    expect(peopleLink(buildNav(navItems, everything))).toBeUndefined();
  });

  it('não esconde o resto da Administração de quem não administra a plataforma', () => {
    const nav = buildNav(navItems, new Set(['workspace:manage']));
    const administration = nav.find(
      (item) => item.kind === 'group' && item.name === 'Administração',
    );

    expect(administration).toMatchObject({
      items: [
        { href: '/administracao/espacos' },
        { href: '/administracao/conexoes' },
        { href: '/administracao/parceiros' },
        { href: '/administracao/integracoes' },
      ],
    });
  });
});

describe('barreira da rota /administracao/pessoas', () => {
  it('abre a quem administra a plataforma', () => {
    expect(opens({ platformAdmin: true })).toBe(true);
  });

  it('fecha a quem não administra, mesmo com todas as permissões do espaço', () => {
    expect(opens({})).toBe(false);
    expect(opens({ permissions: ['workspace:manage', 'members:manage'] })).toBe(
      false,
    );
  });

  it('fecha também as rotas abaixo dela', () => {
    expect(
      allowsRoute({
        pathname: `${PEOPLE}/qualquer`,
        items: navItems,
        permissions: new Set(['workspace:manage']),
        platformAdmin: false,
      }),
    ).toBe(false);
  });
});
