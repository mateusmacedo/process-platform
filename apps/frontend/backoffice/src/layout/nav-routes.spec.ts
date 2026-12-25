import {
  ANY_SESSION,
  activeHref,
  allowsRoute,
  isActivePath,
  type NavItem,
  navItems,
} from './nav';
import { SAMPLE_NAV } from './nav-test-data';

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

interface ActiveParams {
  readonly pathname: string;
  readonly menu?: readonly NavItem[];
}

function active({
  pathname,
  menu = SAMPLE_NAV,
}: ActiveParams): string | undefined {
  return activeHref({ pathname, items: menu });
}

describe('activeHref', () => {
  it('ativa o link solto na própria rota e nas rotas abaixo dela', () => {
    expect(active({ pathname: '/cotacoes' })).toBe('/cotacoes');
    expect(active({ pathname: '/cotacoes/42' })).toBe('/cotacoes');
  });

  it('ativa o filho do grupo na rota dele', () => {
    expect(active({ pathname: '/ocorrencias' })).toBe('/ocorrencias');
  });

  it('entre dois filhos que casam com a rota, ativa só o de endereço mais específico', () => {
    expect(active({ pathname: '/ocorrencias/relatorios' })).toBe(
      '/ocorrencias/relatorios',
    );
    expect(active({ pathname: '/ocorrencias/relatorios/2026' })).toBe(
      '/ocorrencias/relatorios',
    );
  });

  it('escolhe o mais específico em qualquer ordem dos itens', () => {
    const reversed: NavItem[] = [
      {
        kind: 'link',
        name: 'Relatórios',
        href: '/ocorrencias/relatorios',
        permission: ANY_SESSION,
      },
      {
        kind: 'link',
        name: 'Abertas',
        href: '/ocorrencias',
        permission: ANY_SESSION,
      },
    ];

    expect(
      active({ pathname: '/ocorrencias/relatorios', menu: reversed }),
    ).toBe('/ocorrencias/relatorios');
  });

  it('na rota abaixo do pai que não é a de outro filho, ativa o pai', () => {
    expect(active({ pathname: '/ocorrencias/42' })).toBe('/ocorrencias');
  });

  it('não ativa nada na rota que nenhum item cobre, nem pelo título de seção', () => {
    expect(active({ pathname: '/sem-acesso' })).toBeUndefined();
    expect(active({ pathname: '/' })).toBeUndefined();
  });

  it('no menu do painel, ativa "Execuções" na rota das execuções e "Editor" na do editor', () => {
    expect(active({ pathname: '/processos/execucao', menu: navItems })).toBe(
      '/processos/execucao',
    );
    expect(active({ pathname: '/processos', menu: navItems })).toBe(
      '/processos',
    );
    expect(active({ pathname: '/', menu: navItems })).toBe('/');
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

  it('abre as integrações só a quem tem workspace:manage ou administra a plataforma', () => {
    expect(
      allows({
        pathname: '/administracao/integracoes',
        permissions: ['workspace:manage'],
      }),
    ).toBe(true);
    expect(
      allows({
        pathname: '/administracao/integracoes',
        permissions: ['boards:read'],
      }),
    ).toBe(false);
  });

  it('abre as conexões só a quem tem workspace:manage ou administra a plataforma', () => {
    expect(
      allows({
        pathname: '/administracao/conexoes',
        permissions: ['workspace:manage'],
      }),
    ).toBe(true);
    expect(
      allows({
        pathname: '/administracao/conexoes',
        permissions: ['boards:read'],
      }),
    ).toBe(false);
    expect(
      allows({ pathname: '/administracao/conexoes', platformAdmin: true }),
    ).toBe(true);
  });

  it('abre os parceiros só a quem tem workspace:manage ou administra a plataforma', () => {
    const pathname = '/administracao/parceiros';

    expect(allows({ pathname, permissions: ['workspace:manage'] })).toBe(true);
    expect(allows({ pathname, permissions: ['processes:read'] })).toBe(false);
    expect(allows({ pathname, platformAdmin: true })).toBe(true);
  });

  it('abre o editor de processos só a quem tem processes:read', () => {
    expect(
      allows({ pathname: '/processos', permissions: ['processes:read'] }),
    ).toBe(true);
    expect(
      allows({ pathname: '/processos', permissions: ['boards:read'] }),
    ).toBe(false);
    expect(allows({ pathname: '/processos', platformAdmin: true })).toBe(true);
  });

  it('abre as execuções só a quem tem executions:read ou administra a plataforma', () => {
    expect(
      allows({
        pathname: '/processos/execucao',
        permissions: ['executions:read'],
      }),
    ).toBe(true);
    expect(
      allows({ pathname: '/processos/execucao', permissions: ['tasks:read'] }),
    ).toBe(false);
    expect(
      allows({ pathname: '/processos/execucao', platformAdmin: true }),
    ).toBe(true);
  });

  it('abre as tarefas só a quem tem tasks:read ou administra a plataforma', () => {
    expect(
      allows({ pathname: '/processos/tarefas', permissions: ['tasks:read'] }),
    ).toBe(true);
    expect(
      allows({ pathname: '/processos/tarefas', permissions: ['boards:read'] }),
    ).toBe(false);
    expect(
      allows({ pathname: '/processos/tarefas', platformAdmin: true }),
    ).toBe(true);
  });

  it('abre as intervenções só a quem tem executions:read ou administra a plataforma', () => {
    expect(
      allows({
        pathname: '/processos/intervencoes',
        permissions: ['executions:read'],
      }),
    ).toBe(true);
    expect(
      allows({
        pathname: '/processos/intervencoes',
        permissions: ['tasks:read'],
      }),
    ).toBe(false);
    expect(
      allows({ pathname: '/processos/intervencoes', platformAdmin: true }),
    ).toBe(true);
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
    expect(allows({ pathname: '/sem-acesso' })).toBe(true);
  });

  it('vale a permissão do item mais específico que casa com a rota', () => {
    expect(
      allows({
        pathname: '/ocorrencias/relatorios',
        menu: SAMPLE_NAV,
        permissions: [],
      }),
    ).toBe(true);
    expect(allows({ pathname: '/ocorrencias/42', menu: SAMPLE_NAV })).toBe(
      false,
    );
    expect(
      allows({
        pathname: '/ocorrencias/42',
        menu: SAMPLE_NAV,
        permissions: ['operations:read'],
      }),
    ).toBe(true);
  });
});
