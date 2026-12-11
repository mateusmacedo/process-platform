import { useEffect, useRef, useState } from 'react';

import type { BoardApi } from '@/shared/api/board-api';
import type { BoardSummary } from '@/shared/api/board-contract';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { cardHref } from '@/shared/process/card-link';
import { useProcessCatalog } from '@/shared/process/use-process-catalog';

/** O cartão citado como a tabela o mostra: o código e o título, e o endereço que o abre no quadro. */
export interface CardSubject {
  readonly label: string;
  readonly href: string;
}

/** Um quadro do workspace, para o filtro e o nome na tabela. */
export interface BoardOption {
  readonly id: string;
  readonly name: string;
}

/** Os nomes do que cada linha cita, lidos à parte; o que não foi lido fica sem nome. */
export interface CardSubjects {
  readonly boards: readonly BoardOption[];
  readonly boardName: (boardId: string) => string | undefined;
  readonly processName: (processId: string) => string | undefined;
  /** `undefined` enquanto o cartão é lido; `null` quando ele não pôde ser lido. */
  readonly card: (cardId: string) => CardSubject | null | undefined;
}

/** Uma linha que cita um cartão: uma tarefa ou uma execução. */
export interface CardCitation {
  readonly cardId: string;
}

export interface UseCardSubjectsParams {
  readonly workspaceId: string;
  readonly items: readonly CardCitation[];
}

/** WHY: limite de páginas da lista de quadros, para uma resposta com cursor que não acaba não prender a tela. */
const BOARD_PAGES_LIMIT = 20;

interface ReadBoardsParams {
  readonly api: BoardApi;
  readonly workspaceId: string;
}

async function readBoards(params: ReadBoardsParams): Promise<BoardOption[]> {
  const boards: BoardOption[] = [];
  let cursor: string | undefined;
  for (let page = 0; page < BOARD_PAGES_LIMIT; page += 1) {
    const result = await params.api.listBoards({
      workspaceId: params.workspaceId,
      cursor,
    });
    if (!result.ok) {
      return boards;
    }
    for (const board of result.value.items) {
      boards.push(optionOf(board));
    }
    if (result.value.nextCursor === null) {
      return boards;
    }
    cursor = result.value.nextCursor;
  }
  return boards;
}

function optionOf(board: BoardSummary): BoardOption {
  return { id: board.id, name: board.name };
}

/**
 * Lê os quadros do workspace (filtro e nome), o catálogo de processos (nome) e cada cartão citado pelas linhas
 * (código, título e endereço) das telas de tarefas e de execuções. A tabela mostra a linha mesmo sem esses nomes: quem
 * não pode ler o quadro ou o processo vê a linha sem eles.
 *
 * NOTE: `requested` guarda os cartões já pedidos, para a página seguinte pedir só os novos; os de uma página saem
 * juntos, no máximo um por linha da página (20, o tamanho da página dos serviços `task` e `run`).
 */
export function useCardSubjects(params: UseCardSubjectsParams): CardSubjects {
  const { workspaceId, items } = params;
  const api = usePanelApi();
  const catalog = useProcessCatalog();
  const [boards, setBoards] = useState<readonly BoardOption[]>([]);
  const [cards, setCards] = useState<ReadonlyMap<string, CardSubject | null>>(
    new Map(),
  );
  const requested = useRef(new Set<string>());

  useEffect(() => {
    let current = true;
    void readBoards({ api: api.board, workspaceId }).then((read) => {
      if (current) {
        setBoards(read);
      }
    });
    return () => {
      current = false;
    };
  }, [api.board, workspaceId]);

  useEffect(() => {
    const missing: string[] = [];
    for (const item of items) {
      if (!requested.current.has(item.cardId)) {
        requested.current.add(item.cardId);
        missing.push(item.cardId);
      }
    }
    if (missing.length === 0) {
      return;
    }
    void Promise.all(
      missing.map(async (cardId) => {
        const result = await api.cards.viewCard({ workspaceId, cardId });
        const subject: CardSubject | null = result.ok
          ? {
              label: `${result.value.code} ${result.value.title}`,
              href: cardHref({
                boardId: result.value.boardId,
                code: result.value.code,
              }),
            }
          : null;
        return [cardId, subject] as const;
      }),
    ).then((read) => {
      setCards((previous) => new Map([...previous, ...read]));
    });
  }, [api.cards, workspaceId, items]);

  return {
    boards,
    boardName: (boardId) => boards.find((board) => board.id === boardId)?.name,
    processName: (processId) =>
      catalog.processes.find((process) => process.id === processId)?.name,
    card: (cardId) => cards.get(cardId),
  };
}
