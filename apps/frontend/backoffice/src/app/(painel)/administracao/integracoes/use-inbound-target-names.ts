'use client';

import { useEffect, useState } from 'react';
import type { InboundTarget } from '@/shared/api/inbound-integration-contract';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { readBoardChoices, readColumnChoices } from './inbound-boards';

export interface InboundTargetNames {
  /** O nome do quadro; sem ele carregado, o próprio id, para a lista não ficar em branco. */
  readonly boardName: (boardId: string) => string;
  /** O nome da coluna do quadro; sem ele carregado, o id da coluna. */
  readonly columnName: (target: InboundTarget) => string;
}

/** A chave de um id de coluna dentro do quadro, já que colunas de quadros diferentes podem ter o mesmo id. */
function columnKey(boardId: string, columnId: string): string {
  return `${boardId}/${columnId}`;
}

/**
 * Os nomes de quadro e coluna dos destinos de uma lista. Os quadros vêm numa leitura só e as colunas de cada quadro
 * usado numa leitura por quadro, em paralelo; uma falha deixa o id no lugar do nome, sem erro na tela.
 */
export function useInboundTargetNames(
  workspaceId: string,
  targets: readonly InboundTarget[],
): InboundTargetNames {
  const { board } = usePanelApi();
  const [boards, setBoards] = useState<ReadonlyMap<string, string>>(new Map());
  const [columns, setColumns] = useState<ReadonlyMap<string, string>>(
    new Map(),
  );
  const boardIdsKey = [...new Set(targets.map((target) => target.boardId))]
    .sort((a, b) => a.localeCompare(b))
    .join('\n');

  useEffect(() => {
    let active = true;
    const boardIds = boardIdsKey === '' ? [] : boardIdsKey.split('\n');

    async function load() {
      if (boardIds.length === 0) {
        return;
      }
      const choices = await readBoardChoices(board, workspaceId);
      const columnReads = await Promise.all(
        boardIds.map((boardId) =>
          readColumnChoices(board, workspaceId, boardId).then((result) => ({
            boardId,
            result,
          })),
        ),
      );
      if (!active) {
        return;
      }
      if (choices.ok) {
        setBoards(new Map(choices.value.map((item) => [item.id, item.name])));
      }
      const names = new Map<string, string>();
      for (const { boardId, result } of columnReads) {
        if (result.ok) {
          for (const column of result.value) {
            names.set(columnKey(boardId, column.id), column.name);
          }
        }
      }
      setColumns(names);
    }

    void load();
    return () => {
      active = false;
    };
  }, [board, workspaceId, boardIdsKey]);

  return {
    boardName: (boardId) => boards.get(boardId) ?? boardId,
    columnName: (target) =>
      columns.get(columnKey(target.boardId, target.columnId)) ??
      target.columnId,
  };
}
