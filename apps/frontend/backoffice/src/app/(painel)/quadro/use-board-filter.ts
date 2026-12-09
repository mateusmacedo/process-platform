import { useState } from 'react';

import type {
  BoardCard,
  BoardCardType,
  BoardLabel,
  BoardLane,
} from './model/board';
import {
  cardMatchesHierarchy,
  type HierarchyFilter,
  hierarchyIndex,
} from './model/hierarchy-views';
import {
  cardMatchesLabels,
  cardMatchesQuery,
  cardMatchesTypes,
  DEFAULT_TYPE_KEY,
} from './model/search';

export interface UseBoardFilterParams {
  readonly labels: readonly BoardLabel[];
  /** Tipos de card do quadro. */
  readonly types: readonly BoardCardType[];
  /** Prefixo do código dos cards, para a busca achar o card pelo código. */
  readonly keyPrefix: string;
  /** Todas as colunas do quadro: o pai ou o filho de um card pode estar numa coluna oculta. */
  readonly lanes: readonly BoardLane[];
}

export interface BoardFilter {
  readonly query: string;
  readonly setQuery: (query: string) => void;
  /** Etiquetas escolhidas no filtro que ainda existem no quadro. */
  readonly activeLabels: ReadonlySet<string>;
  readonly toggleLabel: (labelId: string) => void;
  readonly clearLabels: () => void;
  /** Tipos escolhidos no filtro que ainda existem no quadro, com a chave vazia para o tipo padrão. */
  readonly activeTypes: ReadonlySet<string>;
  readonly toggleType: (typeKey: string) => void;
  readonly clearTypes: () => void;
  /** Recorte da hierarquia: todos os cards, só os pais, só os filhos ou só os de topo. */
  readonly hierarchy: HierarchyFilter;
  readonly setHierarchy: (hierarchy: HierarchyFilter) => void;
  /** Há busca ou algum filtro (etiqueta, tipo ou hierarquia) em uso. */
  readonly filtering: boolean;
  /** O card passa na busca e em todos os filtros. */
  readonly matches: (card: BoardCard) => boolean;
}

interface ToggledParams {
  readonly current: ReadonlySet<string>;
  readonly key: string;
}

/** O conjunto com a chave, ou sem ela se já estava. */
function toggled({ current, key }: ToggledParams): ReadonlySet<string> {
  const next = new Set(current);
  if (next.has(key)) {
    next.delete(key);
  } else {
    next.add(key);
  }
  return next;
}

/**
 * Busca por texto e filtros do quadro, por etiqueta, por tipo e por hierarquia, que se somam.
 *
 * NOTE: a etiqueta escolhida pode ter sido excluída do quadro; ela sai do filtro (`activeLabels`) sem mexer no que foi
 * escolhido. O mesmo vale para o tipo excluído (`activeTypes`); o tipo padrão nunca sai.
 *
 * NOTE: quem é pai e quem é filho (`index`) é calculado uma vez por desenho, e só com o filtro de hierarquia em uso.
 */
export function useBoardFilter(params: UseBoardFilterParams): BoardFilter {
  const { labels, types, keyPrefix, lanes } = params;
  const [query, setQuery] = useState('');
  const [hierarchy, setHierarchy] = useState<HierarchyFilter>('all');
  const [chosenLabels, setChosenLabels] = useState<ReadonlySet<string>>(
    () => new Set(),
  );
  const [chosenTypes, setChosenTypes] = useState<ReadonlySet<string>>(
    () => new Set(),
  );

  const activeLabels = new Set<string>();
  for (const label of labels) {
    if (chosenLabels.has(label.id)) {
      activeLabels.add(label.id);
    }
  }

  const activeTypes = new Set<string>();
  if (chosenTypes.has(DEFAULT_TYPE_KEY)) {
    activeTypes.add(DEFAULT_TYPE_KEY);
  }
  for (const type of types) {
    if (chosenTypes.has(type.id)) {
      activeTypes.add(type.id);
    }
  }

  function toggleLabel(labelId: string) {
    setChosenLabels((current) => toggled({ current, key: labelId }));
  }

  function toggleType(typeKey: string) {
    setChosenTypes((current) => toggled({ current, key: typeKey }));
  }

  const index = hierarchy === 'all' ? undefined : hierarchyIndex(lanes);

  function matches(card: BoardCard): boolean {
    return (
      cardMatchesQuery({ card, query, labels, keyPrefix, types }) &&
      cardMatchesLabels({ card, labelIds: activeLabels }) &&
      cardMatchesTypes({ card, typeKeys: activeTypes, types }) &&
      (index === undefined ||
        cardMatchesHierarchy({ card, filter: hierarchy, index }))
    );
  }

  return {
    query,
    setQuery,
    activeLabels,
    toggleLabel,
    clearLabels: () => setChosenLabels(new Set()),
    activeTypes,
    toggleType,
    clearTypes: () => setChosenTypes(new Set()),
    hierarchy,
    setHierarchy,
    filtering:
      query.trim() !== '' ||
      activeLabels.size > 0 ||
      activeTypes.size > 0 ||
      hierarchy !== 'all',
    matches,
  };
}
