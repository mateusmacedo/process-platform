'use client';

import { createContext, type ReactNode, useContext } from 'react';

import type { ReadingVersions } from './reading-versions';
import type { BoardReadings } from './store/board-store';

/** O que o quadro do serviço `board` lê à parte e quantas vezes cada leitura ficou velha. */
export interface BoardReadingsScope {
  readonly readings: BoardReadings;
  readonly versions: ReadingVersions;
}

const BoardReadingsContext = createContext<BoardReadingsScope | null>(null);

/** `null` fora do quadro do serviço, como nos testes de uma parte da tela: aí não há o que ler à parte. */
export function useBoardReadings(): BoardReadingsScope | null {
  return useContext(BoardReadingsContext);
}

export interface BoardReadingsProviderProps {
  readonly scope: BoardReadingsScope | null;
  readonly children: ReactNode;
}

export function BoardReadingsProvider({
  scope,
  children,
}: Readonly<BoardReadingsProviderProps>) {
  return (
    <BoardReadingsContext.Provider value={scope}>
      {children}
    </BoardReadingsContext.Provider>
  );
}
