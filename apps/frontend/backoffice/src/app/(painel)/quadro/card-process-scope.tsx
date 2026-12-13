'use client';

import { createContext, type ReactNode, useContext, useMemo } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';

/** O que a seção de processo do card pode fazer, pelas permissões da sessão no workspace ativo. */
export interface ProcessPermissions {
  /** `executions:read`: ler a execução, a linha do tempo e o diagrama. */
  readonly read: boolean;
  /** `executions:start`: iniciar à mão um processo vinculado ao quadro. */
  readonly start: boolean;
  /** `executions:manage`: cancelar, pausar e retomar. */
  readonly manage: boolean;
  /** `tasks:complete`: decidir a etapa. */
  readonly decide: boolean;
  /** `boards:update` e `tasks:complete`: entregar a etapa a um card filho. */
  readonly delegate: boolean;
  /** `boards:update`: tentar de novo a espera por vaga vencida. */
  readonly updateBoard: boolean;
}

/** O workspace e o quadro em que a seção de processo do card chama o `run`, o `task` e o `board`. */
export interface CardProcessScope {
  readonly workspaceId: string;
  /** Sem ele, a seção não lê os vínculos e não oferece o início à mão. */
  readonly boardId?: string;
  readonly permissions: ProcessPermissions;
}

const CardProcessContext = createContext<CardProcessScope | null>(null);

/** O escopo da seção de processo; `null` fora de um quadro com workspace ativo. */
export function useCardProcessScope(): CardProcessScope | null {
  return useContext(CardProcessContext);
}

export interface CardProcessScopeProviderProps {
  readonly boardId?: string;
  readonly children: ReactNode;
}

/** Monta o escopo da seção de processo do card com o workspace ativo da sessão e o quadro aberto. */
export function CardProcessScopeProvider({
  boardId,
  children,
}: Readonly<CardProcessScopeProviderProps>) {
  const session = useOptionalSession();
  const workspaceId = session?.activeWorkspace?.id;
  const scope = useMemo<CardProcessScope | null>(() => {
    if (workspaceId === undefined) {
      return null;
    }
    const allows = (permission: string) =>
      sessionAllows({ session, permission });
    const decide = allows('tasks:complete');
    const updateBoard = allows('boards:update');
    return {
      workspaceId,
      boardId,
      permissions: {
        read: allows('executions:read'),
        start: allows('executions:start'),
        manage: allows('executions:manage'),
        decide,
        delegate: decide && updateBoard,
        updateBoard,
      },
    };
  }, [session, workspaceId, boardId]);
  return (
    <CardProcessContext.Provider value={scope}>
      {children}
    </CardProcessContext.Provider>
  );
}
