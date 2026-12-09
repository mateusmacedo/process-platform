'use client';

import { usePanelApi } from '@/shared/api/panel-api-context';

import { ServiceBoardWorkspace } from './service-board-workspace';
import type { WorkspacePeopleApi } from './store/intent-acceptance';

export interface BoardWorkspaceProps {
  /** As pessoas do espaço, que dão nome a quem age no quadro; sem ela, as do `access` do painel. */
  readonly people?: WorkspacePeopleApi;
}

/**
 * Vários quadros, cada um com o próprio conteúdo e configuração: escolher, criar e excluir. Os quadros vivem no
 * serviço `board`, no workspace ativo.
 */
export function BoardWorkspace({ people }: Readonly<BoardWorkspaceProps>) {
  const api = usePanelApi();
  return <ServiceBoardWorkspace api={api} people={people} />;
}
