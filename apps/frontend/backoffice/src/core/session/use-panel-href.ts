'use client';

import { useCallback } from 'react';

import { withWorkspace } from './panel-address';
import { useOptionalSession } from './session-context';

/** Monta o endereço de uma tela do painel no espaço em uso, para o link copiado ou aberto em outra aba levá-lo. */
export function usePanelHref(): (href: string) => string {
  const workspaceId = useOptionalSession()?.activeWorkspace?.id;
  return useCallback(
    (href: string) => withWorkspace(href, workspaceId),
    [workspaceId],
  );
}
