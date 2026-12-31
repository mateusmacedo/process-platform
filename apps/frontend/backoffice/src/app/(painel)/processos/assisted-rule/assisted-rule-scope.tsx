import { createContext, type ReactNode, useContext, useMemo } from 'react';

import { useAssistanceEnabled } from '@/shared/hooks/use-assistance-enabled';

import { activityResultOf } from '../activity-choices';
import { useActivityChoicesContext } from '../activity-choices-context';
import type { DescriptionSession } from '../description/description-session';
import type { ActivityResult } from '../model/data-catalog';
import type { DraftState } from '../use-draft';
import type { ProcessEditorState } from '../use-process-editor';

/** O que o ajuste assistido de uma regra precisa do editor aberto. */
export interface AssistedRuleScope {
  readonly session: DescriptionSession;
  readonly editor: ProcessEditorState;
  readonly draft: DraftState;
  readonly activityResult: ActivityResult;
}

const SessionContext = createContext<DescriptionSession | null>(null);
const ScopeContext = createContext<AssistedRuleScope | null>(null);

export const AssistedRuleSessionProvider = SessionContext.Provider;

export interface AssistedRuleProviderProps {
  readonly editor: ProcessEditorState;
  readonly draft: DraftState;
  /** Pode atualizar o processo. */
  readonly canSave: boolean;
  readonly children: ReactNode;
}

/** Só oferece o ajuste a quem atualiza o processo e com a chave da assistência ligada. */
export function AssistedRuleProvider({
  editor,
  draft,
  canSave,
  children,
}: Readonly<AssistedRuleProviderProps>) {
  const session = useContext(SessionContext);
  const choices = useActivityChoicesContext();
  const enabled = useAssistanceEnabled({
    workspaceId: session?.workspaceId,
    wanted: canSave,
  });
  const scope = useMemo(
    () =>
      enabled && session !== null
        ? {
            session,
            editor,
            draft,
            activityResult: activityResultOf(choices, editor.declarations),
          }
        : null,
    [enabled, session, editor, draft, choices],
  );
  return (
    <ScopeContext.Provider value={scope}>{children}</ScopeContext.Provider>
  );
}

/** `null` quando o ajuste não é oferecido. */
export function useAssistedRuleScope(): AssistedRuleScope | null {
  return useContext(ScopeContext);
}
