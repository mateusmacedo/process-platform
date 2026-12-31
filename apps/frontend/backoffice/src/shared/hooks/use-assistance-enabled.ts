import { useEffect, useState } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';

export interface AssistanceEnabledParams {
  readonly workspaceId: string | undefined;
  /** Falso para quem não pode usar a função: a chave nem é lida. */
  readonly wanted: boolean;
}

/** A chave `assisted_operations` do espaço; desligada até a leitura confirmar. */
export function useAssistanceEnabled({
  workspaceId,
  wanted,
}: AssistanceEnabledParams): boolean {
  const api = usePanelApi().assistance;
  const [enabled, setEnabled] = useState(false);

  useEffect(() => {
    if (workspaceId === undefined || !wanted) {
      return;
    }
    let current = true;
    void api.readSettings({ workspaceId }).then((result) => {
      if (current) {
        setEnabled(result.ok && result.value.enabled);
      }
    });
    return () => {
      current = false;
    };
  }, [api, workspaceId, wanted]);

  return enabled && wanted;
}
