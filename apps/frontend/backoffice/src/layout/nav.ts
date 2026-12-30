import { cilColumns, cilHome, cilPeople, cilSitemap } from '@coreui/icons';

/** Ícone no formato do `@coreui/icons` (`[viewBox, svg]`), passado direto ao `CIcon`. */
export type NavIcon = string[];

export interface NavBadge {
  readonly text: string;
  readonly color:
    | 'primary'
    | 'secondary'
    | 'success'
    | 'info'
    | 'warning'
    | 'danger';
}

/** Rótulo de seção; some quando nenhum item da seção sobra para o usuário. */
export interface NavTitle {
  readonly kind: 'title';
  readonly name: string;
}

/** Marcador de item que serve a qualquer sessão, sem permissão do catálogo do `access`. */
export const ANY_SESSION = 'any-session';

/** Marcador de item que só quem administra a plataforma vê e abre, sem permissão do catálogo do `access`. */
export const PLATFORM_ADMIN_ONLY = 'platform-admin-only';

export interface NavLink {
  readonly kind: 'link';
  readonly name: string;
  readonly href: string;
  readonly icon?: NavIcon;
  readonly badge?: NavBadge;
  /**
   * Permissão do catálogo do `access`, `ANY_SESSION` para o item que qualquer sessão abre ou `PLATFORM_ADMIN_ONLY`
   * para o que só quem administra a plataforma abre.
   */
  readonly permission: string;
}

/** Submenu recolhível; some quando nenhum filho sobra para o usuário. */
export interface NavGroup {
  readonly kind: 'group';
  readonly name: string;
  readonly icon?: NavIcon;
  readonly badge?: NavBadge;
  readonly items: readonly NavLink[];
}

export type NavItem = NavTitle | NavLink | NavGroup;

/**
 * Menu lateral do painel. As páginas novas entram aqui e em `routes.ts`, para o breadcrumb. A rota que é filha de
 * outra entra como filho do grupo do pai, e a própria rota do pai vira o primeiro filho.
 */
export const navItems: readonly NavItem[] = [
  {
    kind: 'link',
    name: 'Início',
    href: '/',
    icon: cilHome,
    permission: ANY_SESSION,
  },
  {
    kind: 'group',
    name: 'Quadro',
    icon: cilColumns,
    badge: { text: 'Beta', color: 'info' },
    items: [
      {
        kind: 'link',
        name: 'Quadro',
        href: '/quadro',
        permission: 'boards:read',
      },
      {
        kind: 'link',
        name: 'Automações',
        href: '/quadro/automacoes',
        permission: 'boards:read',
      },
    ],
  },
  {
    kind: 'group',
    name: 'Processos',
    icon: cilSitemap,
    badge: { text: 'Beta', color: 'info' },
    items: [
      {
        kind: 'link',
        name: 'Editor',
        href: '/processos',
        permission: 'processes:read',
      },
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
  },
  {
    kind: 'group',
    name: 'Administração',
    icon: cilPeople,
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
  },
];

/** O que a sessão libera: as permissões do workspace ativo e se a pessoa administra a plataforma. */
export interface NavAccess {
  readonly permissions: ReadonlySet<string>;
  readonly platformAdmin: boolean;
}

/**
 * NOTE: quem administra a plataforma tem todas as permissões em qualquer workspace; o item `PLATFORM_ADMIN_ONLY` não
 * é permissão de workspace, então nenhuma permissão da sessão o libera.
 */
function linkAllowance(access: NavAccess): (link: NavLink) => boolean {
  return (link) => {
    if (access.platformAdmin) {
      return true;
    }
    if (link.permission === PLATFORM_ADMIN_ONLY) {
      return false;
    }
    return (
      link.permission === ANY_SESSION || access.permissions.has(link.permission)
    );
  };
}

/** Tira do menu o que a sessão não libera, os grupos que ficaram sem filhos e os títulos que ficaram sem itens. */
export function buildNav(
  items: readonly NavItem[],
  permissions: ReadonlySet<string>,
  platformAdmin = false,
): NavItem[] {
  const allowed = linkAllowance({ permissions, platformAdmin });
  const visible = items.flatMap((item): NavItem[] => {
    if (item.kind === 'link') {
      return allowed(item) ? [item] : [];
    }
    if (item.kind === 'group') {
      const children = item.items.filter(allowed);
      return children.length ? [{ ...item, items: children }] : [];
    }
    return [item];
  });
  return visible.filter(
    (item, index) =>
      item.kind !== 'title' || hasEntryBeforeNextTitle(visible, index),
  );
}

function isWorkspaceFree(link: NavLink): boolean {
  return (
    link.permission === ANY_SESSION || link.permission === PLATFORM_ADMIN_ONLY
  );
}

/** A rota abre sem espaço: não é de item nenhum do menu, ou é de um que não pertence a um espaço. */
export function isWorkspaceFreeRoute(pathname: string): boolean {
  const link = activeLink({ pathname, items: navItems });
  return link === undefined || isWorkspaceFree(link);
}

/** O menu de quem está sem espaço aberto: só as telas que não são de um espaço. */
export function buildNavWithoutWorkspace(
  items: readonly NavItem[],
  platformAdmin = false,
): NavItem[] {
  const independent = items
    .map((item) =>
      item.kind === 'group'
        ? { ...item, items: item.items.filter(isWorkspaceFree) }
        : item,
    )
    .filter((item) => item.kind !== 'link' || isWorkspaceFree(item));
  return buildNav(independent, new Set(), platformAdmin);
}

function hasEntryBeforeNextTitle(
  items: readonly NavItem[],
  titleIndex: number,
): boolean {
  const next = items[titleIndex + 1];
  return !!next && next.kind !== 'title';
}

/** O endereço casa com a própria rota e com as rotas abaixo dela; a raiz só com a raiz. */
export function isActivePath(pathname: string, href: string): boolean {
  if (href === '/') {
    return pathname === '/';
  }
  return pathname === href || pathname.startsWith(`${href}/`);
}

function linksOf(items: readonly NavItem[]): readonly NavLink[] {
  const links: NavLink[] = [];
  for (const item of items) {
    if (item.kind === 'link') {
      links.push(item);
    }
    if (item.kind === 'group') {
      links.push(...item.items);
    }
  }
  return links;
}

export interface ActiveHrefParams {
  readonly pathname: string;
  readonly items: readonly NavItem[];
}

/**
 * Endereço do item ativo do menu: entre os links que casam com a rota, só o mais específico, que é o de endereço mais
 * longo. Em `/processos/execucao` fica ativo "Execuções", e não "Editor", cujo endereço é prefixo do dela. `undefined`
 * quando nenhum item casa.
 */
export function activeHref(params: ActiveHrefParams): string | undefined {
  return activeLink(params)?.href;
}

function activeLink(params: ActiveHrefParams): NavLink | undefined {
  const { pathname, items } = params;
  let active: NavLink | undefined;
  for (const link of linksOf(items)) {
    if (!isActivePath(pathname, link.href)) {
      continue;
    }
    if (active === undefined || link.href.length > active.href.length) {
      active = link;
    }
  }
  return active;
}

export interface RouteAccessParams extends NavAccess {
  readonly pathname: string;
  readonly items: readonly NavItem[];
}

/**
 * A sessão pode abrir a rota: vale a `permission` do item do menu que fica ativo nela, o de endereço mais longo, como
 * em `activeHref`. Rota que nenhum item cobre, e item `ANY_SESSION`, são livres.
 *
 * NOTE: é conveniência de interface, como o filtro do menu; quem protege o dado é o servidor que o entrega.
 */
export function allowsRoute(params: RouteAccessParams): boolean {
  const link = activeLink(params);
  if (link === undefined) {
    return true;
  }
  return linkAllowance(params)(link);
}
