'use client';

import { useCallback, useEffect, useMemo, useState } from 'react';

import {
  resolveActiveWorkspace,
  TAB_WORKSPACE_STORAGE_KEY,
} from '@/core/session/active-workspace';
import { requestedWorkspaceOf } from '@/core/session/panel-address';
import type {
  Session,
  SessionStatus,
  SessionUser,
  WorkspaceAccess,
} from '@/core/session/session';
import { SIGN_IN_PAGE, signInPageUrl } from '@/core/session/session-routes';
import type { SessionApi, SessionCheck } from '@/shared/api/session-api';

import { useForbiddenRecheck } from './use-forbidden-recheck';

/** `navigate` troca o endereço do navegador; `currentPath` devolve o caminho com a query, como `/quadro?x=1`. */
export interface BffSessionOptions {
  readonly api: SessionApi;
  readonly navigate: (url: string) => void;
  readonly currentPath: () => string;
}

interface SessionState {
  readonly status: SessionStatus;
  readonly user: SessionUser | null;
  readonly platformAdmin: boolean;
  readonly workspaces: readonly WorkspaceAccess[];
  readonly recentWorkspaceIds?: readonly string[];
  readonly error?: string;
}

interface WorkspaceChoice {
  readonly addressId: string | null;
  readonly tabId: string | null;
  readonly lostId?: string;
}

const NO_PERMISSIONS: ReadonlySet<string> = new Set();
const NO_ACCESS = { platformAdmin: false, workspaces: [] };

const LOADING: SessionState = { status: 'loading', user: null, ...NO_ACCESS };
const SIGNED_OUT: SessionState = {
  status: 'expired',
  user: null,
  ...NO_ACCESS,
};
const UNAVAILABLE: SessionState = {
  status: 'error',
  user: null,
  ...NO_ACCESS,
  error: 'Não foi possível verificar sua sessão agora.',
};

/**
 * WHY: armazenamento bloqueado ou indisponível (modo privado, render no servidor) não pode derrubar a sessão; sem
 * escolha salva, vale a ordem de `resolveActiveWorkspace`.
 */
function readTabWorkspaceId(): string | null {
  try {
    return window.sessionStorage.getItem(TAB_WORKSPACE_STORAGE_KEY);
  } catch {
    return null;
  }
}

/** WHY: o erro é descartado porque, com o armazenamento cheio ou bloqueado, o endereço ainda leva o espaço. */
function writeTabWorkspaceId(workspaceId: string): void {
  try {
    window.sessionStorage.setItem(TAB_WORKSPACE_STORAGE_KEY, workspaceId);
  } catch {}
}

/** WHY: no render do servidor não há endereço; a escolha é relida no navegador. */
function initialChoice(currentPath: () => string): WorkspaceChoice {
  try {
    return {
      addressId: requestedWorkspaceOf(currentPath()),
      tabId: readTabWorkspaceId(),
    };
  } catch {
    return { addressId: null, tabId: null };
  }
}

function permissionsOf(
  workspace: WorkspaceAccess | undefined,
): ReadonlySet<string> {
  if (!workspace) {
    return NO_PERMISSIONS;
  }
  return new Set(workspace.permissions);
}

function isSignInPage(path: string): boolean {
  const [pathname] = path.split('?');
  return pathname === SIGN_IN_PAGE || pathname.startsWith(`${SIGN_IN_PAGE}/`);
}

function stateOf(check: SessionCheck): SessionState {
  switch (check.kind) {
    case 'signed-in':
      return {
        status: 'ready',
        user: check.user,
        platformAdmin: check.access.platformAdmin,
        workspaces: check.access.workspaces,
      };
    case 'signed-out':
      return SIGNED_OUT;
    case 'unavailable':
      return UNAVAILABLE;
  }
}

/**
 * A sessão real do painel, lida do BFF. O menu usa as permissões do espaço ativo, que vem do endereço, da aba, da
 * conta ou do começo da lista.
 *
 * WHY: quem chega sem sessão vai para a página de entrar com o caminho de volta, e a sessão segue `loading` até a
 * navegação acontecer, para a tela não piscar com o aviso de sessão expirada. Só a própria página de entrar vê o
 * estado `expired`.
 *
 * WHY: o espaço resolvido vira a escolha da aba, para a perda dele ser reconhecida numa releitura da sessão.
 *
 * NOTE: `reload` navega para o endereço atual, o que recarrega a página e refaz a leitura da sessão. `recheck` relê a
 * sessão sem sair da página, pelas mesmas regras da leitura inicial, mas a falha passageira do BFF (rede, tempo
 * esgotado ou `5xx`) mantém o estado que a tela tem, em vez de trocá-la pelo erro.
 */
export function useBffSession({
  api,
  navigate,
  currentPath,
}: BffSessionOptions): Session {
  const [state, setState] = useState<SessionState>(LOADING);
  const [choice, setChoice] = useState(() => initialChoice(currentPath));

  const applyCheck = useCallback(
    (check: SessionCheck) => {
      const path = currentPath();
      if (check.kind === 'signed-out' && !isSignInPage(path)) {
        navigate(signInPageUrl(path));
        return;
      }
      setState(stateOf(check));
    },
    [navigate, currentPath],
  );

  useEffect(() => {
    let active = true;
    void api.current().then((check) => {
      if (active) {
        applyCheck(check);
      }
    });
    return () => {
      active = false;
    };
  }, [api, applyCheck]);

  const reload = useCallback(() => {
    navigate(currentPath());
  }, [navigate, currentPath]);

  const recheck = useCallback(() => {
    void api.current().then((check) => {
      if (check.kind !== 'unavailable') {
        applyCheck(check);
      }
    });
  }, [api, applyCheck]);

  const signIn = useCallback(() => {
    const path = currentPath();
    navigate(signInPageUrl(isSignInPage(path) ? null : path));
  }, [navigate, currentPath]);

  const signOut = useCallback(() => {
    void api.end().then(() => navigate(SIGN_IN_PAGE));
  }, [api, navigate]);

  const selectWorkspace = useCallback((workspaceId: string) => {
    setChoice(({ tabId }) => ({ addressId: workspaceId, tabId }));
  }, []);

  const {
    workspace: activeWorkspace,
    lostId,
    refusedId,
  } = resolveActiveWorkspace({
    workspaces: state.workspaces,
    accountIds: state.recentWorkspaceIds,
    ...choice,
  });
  const resolvedId = activeWorkspace?.id;

  if (resolvedId !== undefined && resolvedId !== choice.tabId) {
    setChoice({
      addressId: lostId === undefined ? choice.addressId : null,
      tabId: resolvedId,
      lostId: lostId ?? choice.lostId,
    });
  }

  useEffect(() => {
    if (choice.tabId !== null) {
      writeTabWorkspaceId(choice.tabId);
    }
  }, [choice.tabId]);

  useForbiddenRecheck({ workspaceId: resolvedId, recheck });

  return useMemo(
    () => ({
      ...state,
      permissions: permissionsOf(activeWorkspace),
      activeWorkspace,
      lostWorkspaceId: choice.lostId,
      refusedWorkspaceId: refusedId,
      reload,
      recheck,
      signIn,
      signOut,
      selectWorkspace,
    }),
    [
      state,
      activeWorkspace,
      choice.lostId,
      refusedId,
      reload,
      recheck,
      signIn,
      signOut,
      selectWorkspace,
    ],
  );
}
