'use client';

import { useRouter, useSearchParams } from 'next/navigation';
import { useEffect, useState } from 'react';

import { withWorkspace } from '@/core/session/panel-address';
import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';
import { createAccessApi } from '@/shared/api/access-api';
import { boardErrorMessage } from '@/shared/api/board-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';

import { BOARD_PARAM } from '../use-board-address';
import { AutomationsContent } from './automations-content';

const ACCESS_API = createAccessApi();

type OpenerState =
  | { readonly kind: 'loading' }
  | { readonly kind: 'failed'; readonly message: string }
  | { readonly kind: 'empty' };

interface BoardOpenerProps {
  readonly workspaceId: string;
}

/**
 * Quando o endereço não pede um quadro (o item do menu leva até aqui sem ele), abre o primeiro quadro do espaço de
 * trabalho, trocando o endereço por `?quadro=<id>`, como a tela do quadro faz. Sem quadro nenhum, diz isso.
 */
function BoardOpener({ workspaceId }: Readonly<BoardOpenerProps>) {
  const { board: api } = usePanelApi();
  const router = useRouter();
  const [state, setState] = useState<OpenerState>({ kind: 'loading' });
  const [attempt, setAttempt] = useState(0);

  // biome-ignore lint/correctness/useExhaustiveDependencies: `attempt` só pede a releitura
  useEffect(() => {
    let current = true;
    const open = async () => {
      const result = await api.listBoards({ workspaceId });
      if (!current) {
        return;
      }
      if (!result.ok) {
        setState({ kind: 'failed', message: boardErrorMessage(result.error) });
        return;
      }
      const [first] = result.value.items;
      if (first === undefined) {
        setState({ kind: 'empty' });
        return;
      }
      const query = new URLSearchParams({ [BOARD_PARAM]: first.id });
      router.replace(
        withWorkspace(`/quadro/automacoes?${query.toString()}`, workspaceId),
      );
    };
    void open();
    return () => {
      current = false;
    };
  }, [api, router, workspaceId, attempt]);

  if (state.kind === 'loading') {
    return <LoadingState label="Abrindo o quadro…" />;
  }
  if (state.kind === 'failed') {
    return (
      <ErrorState
        message={state.message}
        onRetry={() => {
          setState({ kind: 'loading' });
          setAttempt((count) => count + 1);
        }}
      />
    );
  }
  return (
    <EmptyState message="Este espaço de trabalho ainda não tem quadros." />
  );
}

/**
 * "Automações" do quadro aberto: o quadro vem do endereço (`?quadro=`), como na tela do quadro; sem ele, abre o primeiro
 * do espaço. A tela só lê a lista com `boards:read` e só edita com `boards:update`.
 */
export function AutomationsScreen() {
  const session = useOptionalSession();
  const searchParams = useSearchParams();
  const boardId = searchParams.get(BOARD_PARAM);
  const workspaceId = session?.activeWorkspace?.id;
  if (session === null || workspaceId === undefined) {
    return (
      <EmptyState message="Escolha um espaço de trabalho para ver as automações." />
    );
  }
  if (!sessionAllows({ session, permission: 'boards:read' })) {
    return (
      <EmptyState message="Você não tem permissão para ver as automações deste quadro." />
    );
  }
  if (boardId === null) {
    return <BoardOpener workspaceId={workspaceId} />;
  }
  return (
    <AutomationsContent
      access={ACCESS_API}
      boardId={boardId}
      canEdit={sessionAllows({ session, permission: 'boards:update' })}
      key={`${workspaceId}:${boardId}`}
      workspaceId={workspaceId}
    />
  );
}
