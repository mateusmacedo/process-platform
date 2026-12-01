'use client';

import { createContext, type ReactNode, useContext, useState } from 'react';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type { WorkspaceBoard } from './model/workspace';
import {
  createBrowserRelatedBoards,
  createHttpRelatedBoards,
  type RelatedBoards,
} from './store/related-boards';

/** O quadro aberto, os outros quadros e onde a outra ponta de cada relação é lida e gravada. */
export interface RelationsScope {
  readonly boardId: string;
  readonly boardName: string;
  /** Os quadros que podem receber a outra ponta, sem o aberto. */
  readonly otherBoards: readonly WorkspaceBoard[];
  readonly related: RelatedBoards;
}

const RelationsContext = createContext<RelationsScope | null>(null);

/** `null` fora de uma tela com vários quadros: aí o card não mostra a seção de relações. */
export function useRelationsScope(): RelationsScope | null {
  return useContext(RelationsContext);
}

/** Os outros quadros na API do painel, quando ela está ligada, ou no navegador; a escolha é feita ao montar. */
export function useRelatedBoards(): RelatedBoards {
  const api = usePanelApi();
  const [related] = useState<RelatedBoards>(() =>
    api ? createHttpRelatedBoards(api.boards) : createBrowserRelatedBoards(),
  );
  return related;
}

export interface RelationsProviderProps {
  readonly scope: RelationsScope;
  readonly children: ReactNode;
}

export function RelationsProvider({
  scope,
  children,
}: Readonly<RelationsProviderProps>) {
  return (
    <RelationsContext.Provider value={scope}>
      {children}
    </RelationsContext.Provider>
  );
}
