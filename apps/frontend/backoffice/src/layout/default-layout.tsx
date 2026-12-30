'use client';

import { CContainer } from '@coreui/react';
import { usePathname, useRouter } from 'next/navigation';
import { type ReactNode, useEffect } from 'react';

import { lacksWorkspace } from '@/core/session/no-workspace';
import type { Session } from '@/core/session/session';
import { useSession } from '@/core/session/session-context';
import { NO_ACCESS_PAGE } from '@/core/session/session-routes';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import { SESSION_EXPIRED_MESSAGE } from '@/shared/api/api-result';
import { ErrorState, LoadingState } from '@/shared/ui/states';
import { AppFooter } from './app-footer';
import { AppHeader } from './app-header';
import { AppSidebar } from './app-sidebar';
import { HistorySwitchGuard } from './history-switch-guard';
import { allowsRoute, navItems } from './nav';
import { ShellProvider } from './shell-context';
import { WorkspaceGate } from './workspace-gate';

const LOADING_LABEL = 'Carregando suas permissões…';

export interface SessionGateProps {
  readonly children: ReactNode;
}

interface RouteSessionParams {
  readonly session: Session;
  readonly pathname: string;
}

/** Sem workspace, nenhuma rota serve; com a sessão pronta, só a que o item do menu libera no workspace ativo. */
function lacksRouteAccess({ session, pathname }: RouteSessionParams): boolean {
  if (lacksWorkspace(session)) {
    return true;
  }
  if (session.status !== 'ready') {
    return false;
  }
  return !allowsRoute({
    pathname,
    items: navItems,
    permissions: session.permissions,
    platformAdmin: session.platformAdmin === true,
  });
}

/**
 * Leva para a página sem acesso quem não tem workspace, em qualquer rota do painel, e quem abre uma rota cujo item do
 * menu pede uma permissão que o workspace ativo não dá. Devolve `true` enquanto a pessoa está numa rota que não pode
 * ver.
 *
 * WHY: a navegação pelos links do painel não recarrega a página, e a troca de workspace muda as permissões, então a
 * checagem roda a cada troca de rota e de sessão, e não só quando a sessão é lida.
 */
function useNoAccessRedirect(): boolean {
  const session = useSession();
  const pathname = usePathname();
  const router = useRouter();
  const mustLeave =
    pathname !== NO_ACCESS_PAGE && lacksRouteAccess({ session, pathname });

  useEffect(() => {
    if (mustLeave) {
      router.replace(NO_ACCESS_PAGE);
    }
  }, [mustLeave, router]);

  return mustLeave;
}

/**
 * WHY: um estado novo no contrato da sessão precisa de uma tela no `SessionGate`; falhar alto evita liberar a página
 * sem querer, e o parâmetro `never` faz o compilador apontar o caso que faltou.
 */
function failOnUnhandledStatus(status: never): never {
  throw new Error(`Estado de sessão sem tela: ${String(status)}`);
}

/**
 * Enquanto a sessão não fica pronta, o estado dela ocupa o lugar da página. O carregamento também cobre o instante
 * em que quem não tem workspace é levado para a página sem acesso.
 */
export function SessionGate({ children }: Readonly<SessionGateProps>) {
  const { status, error, reload, signIn } = useSession();
  const leaving = useNoAccessRedirect();
  if (leaving) {
    return <LoadingState label={LOADING_LABEL} />;
  }
  switch (status) {
    case 'loading':
      return <LoadingState label={LOADING_LABEL} />;
    case 'error':
      return (
        <ErrorState
          detail={error}
          message="Não foi possível carregar suas permissões."
          onRetry={reload}
        />
      );
    case 'expired':
      return (
        <ErrorState
          actionLabel={signIn ? 'Entrar de novo' : 'Recarregar'}
          message={SESSION_EXPIRED_MESSAGE}
          onRetry={signIn ?? reload}
        />
      );
    case 'ready':
      return children;
    default:
      return failOnUnhandledStatus(status);
  }
}

export interface DefaultLayoutProps {
  readonly children: ReactNode;
}

/** Layout do template do CoreUI: menu lateral, cabeçalho, conteúdo e rodapé. */
export function DefaultLayout({ children }: Readonly<DefaultLayoutProps>) {
  return (
    <SwitchGuardProvider>
      <ShellProvider>
        <a
          className="skip-link btn btn-primary position-fixed top-0 start-0 m-2"
          href="#conteudo"
          style={{ zIndex: 2000 }}
        >
          Pular para o conteúdo
        </a>
        <HistorySwitchGuard />
        <AppSidebar />
        <div className="wrapper d-flex flex-column min-vh-100">
          <AppHeader />
          <main className="body flex-grow-1" id="conteudo">
            <CContainer className="h-auto px-4" fluid>
              <WorkspaceGate>
                <SessionGate>{children}</SessionGate>
              </WorkspaceGate>
            </CContainer>
          </main>
          <AppFooter />
        </div>
      </ShellProvider>
    </SwitchGuardProvider>
  );
}
