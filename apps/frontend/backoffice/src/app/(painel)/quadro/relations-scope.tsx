'use client';

import {
  createContext,
  type ReactNode,
  useContext,
  useMemo,
  useState,
} from 'react';

import type { WorkspaceBoard } from './model/workspace';
import {
  createBrowserRelatedBoards,
  createServiceRelatedBoards,
  type RelatedBoards,
  type ServiceRelatedBoardsParams,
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

/** Os outros quadros guardados no navegador, com a API do painel desligada. */
export function useRelatedBoards(): RelatedBoards {
  const [related] = useState<RelatedBoards>(createBrowserRelatedBoards);
  return related;
}

/** Os outros quadros do workspace no serviço `board`; trocar de workspace troca a leitura. */
export function useServiceRelatedBoards(
  params: ServiceRelatedBoardsParams,
): RelatedBoards {
  const { api, workspaceId } = params;
  const { board, cards } = api;
  return useMemo(
    () => createServiceRelatedBoards({ api: { board, cards }, workspaceId }),
    [board, cards, workspaceId],
  );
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
