'use client';

import { useEffect, useState } from 'react';

import { guardTraversals } from '@/core/session/history-position';
import { requestedWorkspaceOf } from '@/core/session/panel-address';
import { useSession } from '@/core/session/session-context';
import { useSwitchGuards } from '@/core/session/switch-guards';

import type { UnsavedSwitch } from './unsaved-changes';
import { WorkspaceDialog } from './workspace-dialog';

/**
 * A mesma pergunta da troca de espaço quando o voltar ou o avançar do navegador leva a outro com alteração não salva.
 * A tela atual e o endereço dela ficam como estão até a resposta.
 *
 * NOTE: com um diálogo de troca já aberto, todo voltar ou avançar é desfeito, e nenhum outro abre.
 */
export function HistorySwitchGuard() {
  const guards = useSwitchGuards();
  const activeId = useSession().activeWorkspace?.id;
  const [interrupted, setInterrupted] = useState<UnsavedSwitch>();

  useEffect(
    () =>
      guardTraversals(({ url, resume }) => {
        if (guards?.hasOpenDialog()) {
          return true;
        }
        const requested = requestedWorkspaceOf(url);
        const pending = guards?.pending() ?? [];
        const leaving =
          activeId !== undefined &&
          requested !== null &&
          requested !== activeId;
        if (!leaving || pending.length === 0) {
          return false;
        }
        const proceed = () => {
          setInterrupted(undefined);
          resume();
        };
        setInterrupted({ pending, proceed });
        return true;
      }),
    [guards, activeId],
  );

  if (!interrupted) {
    return null;
  }
  return (
    <WorkspaceDialog
      interrupted={interrupted}
      onClose={() => setInterrupted(undefined)}
    />
  );
}
