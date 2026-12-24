import type { GroupKind } from './access-contract';

export interface GroupKindLabel {
  readonly singular: string;
  readonly plural: string;
}

/** Os nomes de tela dos tipos de agrupamento do diretório do espaço. */
export const GROUP_KIND_LABELS: Readonly<Record<GroupKind, GroupKindLabel>> = {
  group: { singular: 'Grupo', plural: 'Grupos' },
  position: { singular: 'Cargo', plural: 'Cargos' },
  unit: { singular: 'Unidade', plural: 'Unidades' },
};
