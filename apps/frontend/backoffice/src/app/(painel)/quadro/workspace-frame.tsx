'use client';

import { CAlert, CButton } from '@coreui/react';
import { type ReactNode, useRef } from 'react';

import { BoardLoadState } from './board-load-state';
import { BoardSwitcher } from './board-switcher';
import {
  useWorkspaceDialog,
  WorkspaceDialogs,
} from './dialogs/workspace-dialogs';
import { validBoardName, type WorkspaceBoard } from './model/workspace';
import { useBoardAddress } from './use-board-address';
import type { WorkspaceState } from './workspace-state';

export interface WorkspaceFrameProps {
  readonly workspace: WorkspaceState;
  /** O quadro aberto, desenhado por quem guarda os quadros. */
  readonly renderBoard: (active: WorkspaceBoard) => ReactNode;
  /** Sem quadro na lista, quem pode criar vê a ação de criar no aviso. */
  readonly canCreate: boolean;
}

interface NoBoardsProps {
  /** Quem pode criar vê a ação de criar no aviso. */
  readonly canCreate: boolean;
  readonly onCreate: () => void;
}

/** O aviso do espaço sem nenhum quadro. */
function NoBoards({ canCreate, onCreate }: Readonly<NoBoardsProps>) {
  return (
    <div className="text-center py-5">
      <output className="d-block mb-3">Nenhum quadro neste espaço.</output>
      {canCreate ? (
        <CButton type="button" color="primary" onClick={onCreate}>
          Criar quadro
        </CButton>
      ) : null}
    </div>
  );
}

/**
 * O que a tela de vários quadros tem em volta do quadro aberto: o aviso de carregando e o de erro da lista, a falha de
 * uma mudança na lista, o seletor com criar e excluir, o aviso de nenhum quadro e as janelas de criar e excluir. O
 * quadro aberto vai para o endereço (`?quadro=<id>`), para o link copiado de um card abrir no quadro certo.
 */
export function WorkspaceFrame({
  workspace,
  renderBoard,
  canCreate,
}: Readonly<WorkspaceFrameProps>) {
  const { boards, activeId, loaded, phase, commands } = workspace;
  const workspaceDialog = useWorkspaceDialog();
  const selectRef = useRef<HTMLSelectElement>(null);
  const active = boards.find((board) => board.id === activeId);

  useBoardAddress({
    ready: loaded,
    boardId: activeId,
    onRequested: (requested) => {
      const known = boards.some((board) => board.id === requested);
      if (known) {
        commands.select(requested);
      }
      return known;
    },
  });

  if (phase.kind !== 'ready') {
    return (
      <BoardLoadState
        phase={phase}
        loadingLabel="Carregando os quadros…"
        failedMessage="Não foi possível carregar os quadros."
        onRetry={workspace.retryLoad}
      />
    );
  }

  return (
    <>
      {workspace.failure ? (
        <CAlert
          color="danger"
          dismissible
          className="py-2"
          onClose={workspace.dismissFailure}
        >
          {workspace.failure}
        </CAlert>
      ) : null}
      {boards.length === 0 ? (
        <NoBoards canCreate={canCreate} onCreate={workspaceDialog.openNew} />
      ) : (
        <BoardSwitcher
          boards={boards}
          activeId={activeId}
          selectRef={selectRef}
          onSelect={commands.select}
          onNew={workspaceDialog.openNew}
          onRemove={() => {
            if (active) {
              workspaceDialog.openRemove(active);
            }
          }}
        />
      )}
      {active ? renderBoard(active) : null}
      <WorkspaceDialogs
        dialog={workspaceDialog.dialog}
        validateNewName={(name) => validBoardName({ boards, name })}
        onCreate={(values) => {
          void commands.create(values);
        }}
        onRemove={commands.remove}
        onClose={workspaceDialog.close}
        onClosed={() => selectRef.current?.focus()}
      />
    </>
  );
}
