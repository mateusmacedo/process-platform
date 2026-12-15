import { ANY_SESSION, type NavItem } from './nav';

/** Um menu com títulos, link com e sem permissão, grupo e um título sem itens. */
export const SAMPLE_NAV: NavItem[] = [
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
      {
        kind: 'link',
        name: 'Relatórios',
        href: '/ocorrencias/relatorios',
        permission: ANY_SESSION,
      },
    ],
  },
  { kind: 'title', name: 'Sem itens' },
];
