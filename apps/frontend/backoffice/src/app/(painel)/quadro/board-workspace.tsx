'use client';

import { PANEL_API_OFF_MESSAGE } from '@/shared/api/panel-api';
import { usePanelApi } from '@/shared/api/panel-api-context';

import { ServiceBoardWorkspace } from './service-board-workspace';
import type { WorkspacePeopleApi } from './store/intent-acceptance';

export interface BoardWorkspaceProps {
  /** As pessoas do espaço, que dão nome a quem age no quadro; sem ela, as do `access` do painel. */
  readonly people?: WorkspacePeopleApi;
}

/**
 * Vários quadros, cada um com o próprio conteúdo e configuração: escolher, criar e excluir. Os quadros vivem no
 * serviço `board`, no workspace ativo; com a API do painel desligada, não há onde lê-los.
 */
export function BoardWorkspace({ people }: Readonly<BoardWorkspaceProps>) {
  const api = usePanelApi();
  if (!api) {
    return (
      <output className="d-block text-body-secondary py-5 mb-3 text-center">
        {PANEL_API_OFF_MESSAGE}
      </output>
    );
  }
  return <ServiceBoardWorkspace api={api} people={people} />;
}
