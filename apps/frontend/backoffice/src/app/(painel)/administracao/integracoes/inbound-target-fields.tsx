'use client';

import { CFormSelect } from '@coreui/react';
import { useCallback, useEffect, useRef, useState } from 'react';
import type { BoardSummary, ColumnData } from '@/shared/api/board-contract';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';
import { readBoardChoices, readColumnChoices } from './inbound-boards';
import type { InboundProblems } from './inbound-draft';

export interface InboundTargetFieldsProps {
  readonly workspaceId: string;
  readonly boardId: string;
  readonly columnId: string;
  readonly problems: InboundProblems;
  readonly onBoardChange: (boardId: string) => void;
  readonly onColumnChange: (columnId: string) => void;
}

type Load<T> =
  | { readonly kind: 'loading' }
  | { readonly kind: 'ready'; readonly items: readonly T[] }
  | { readonly kind: 'failed'; readonly message: string };

/**
 * O seletor de quadro e coluna de uma integração de cartão. Os quadros vêm da mesma leitura da lista, e as colunas do
 * quadro escolhido; uma falha de leitura aparece com a mensagem e, se a pessoa quiser, tenta de novo.
 */
export function InboundTargetFields({
  workspaceId,
  boardId,
  columnId,
  problems,
  onBoardChange,
  onColumnChange,
}: Readonly<InboundTargetFieldsProps>) {
  const { board } = usePanelApi();
  const [boards, setBoards] = useState<Load<BoardSummary>>({ kind: 'loading' });
  const [columns, setColumns] = useState<Load<ColumnData>>({ kind: 'loading' });
  const latestColumnsRead = useRef(0);

  const loadBoards = useCallback(async () => {
    setBoards({ kind: 'loading' });
    const result = await readBoardChoices(board, workspaceId);
    setBoards(
      result.ok
        ? { kind: 'ready', items: result.value }
        : { kind: 'failed', message: result.error.message },
    );
  }, [board, workspaceId]);

  const loadColumns = useCallback(async () => {
    if (boardId === '') {
      setColumns({ kind: 'ready', items: [] });
      return;
    }
    latestColumnsRead.current += 1;
    const read = latestColumnsRead.current;
    setColumns({ kind: 'loading' });
    const result = await readColumnChoices(board, workspaceId, boardId);
    // WHY: só a leitura do quadro escolhido por último pode mudar a tela; uma resposta antiga chega depois e seria errada.
    if (read !== latestColumnsRead.current) {
      return;
    }
    setColumns(
      result.ok
        ? { kind: 'ready', items: result.value }
        : { kind: 'failed', message: result.error.message },
    );
  }, [board, workspaceId, boardId]);

  useEffect(() => {
    void loadBoards();
  }, [loadBoards]);

  useEffect(() => {
    void loadColumns();
  }, [loadColumns]);

  if (boards.kind === 'loading') {
    return <LoadingState label="Carregando os quadros…" />;
  }
  if (boards.kind === 'failed') {
    return (
      <ErrorState message={boards.message} onRetry={() => void loadBoards()} />
    );
  }
  if (boards.items.length === 0) {
    return <EmptyState message="Este espaço ainda não tem quadros." />;
  }

  return (
    <>
      <div className="mb-3">
        <label className="form-label" htmlFor="inbound-board">
          Quadro
        </label>
        <CFormSelect
          aria-describedby={
            problems.boardId ? 'inbound-board-error' : undefined
          }
          id="inbound-board"
          invalid={problems.boardId !== undefined}
          onChange={(event) => onBoardChange(event.target.value)}
          value={boardId}
        >
          <option value="">Escolha um quadro</option>
          {boards.items.map((item) => (
            <option key={item.id} value={item.id}>
              {item.name}
            </option>
          ))}
        </CFormSelect>
        {problems.boardId && (
          <div className="invalid-feedback d-block" id="inbound-board-error">
            {problems.boardId}
          </div>
        )}
      </div>
      <div className="mb-3">
        <label className="form-label" htmlFor="inbound-column">
          Coluna
        </label>
        {columns.kind === 'loading' && (
          <LoadingState label="Carregando as colunas…" />
        )}
        {columns.kind === 'failed' && (
          <ErrorState
            message={columns.message}
            onRetry={() => void loadColumns()}
          />
        )}
        {columns.kind === 'ready' && (
          <CFormSelect
            aria-describedby={
              problems.columnId ? 'inbound-column-error' : undefined
            }
            disabled={boardId === ''}
            id="inbound-column"
            invalid={problems.columnId !== undefined}
            onChange={(event) => onColumnChange(event.target.value)}
            value={columnId}
          >
            <option value="">Escolha uma coluna</option>
            {columns.items.map((item) => (
              <option key={item.id} value={item.id}>
                {item.name}
              </option>
            ))}
          </CFormSelect>
        )}
        {problems.columnId && (
          <div className="invalid-feedback d-block" id="inbound-column-error">
            {problems.columnId}
          </div>
        )}
      </div>
    </>
  );
}
