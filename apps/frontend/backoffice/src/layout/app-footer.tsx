'use client';

import { CFooter } from '@coreui/react';
import { Suspense } from 'react';

import { panelCredit } from '@/core/config/app-config';
import { useAppConfig } from '@/core/config/app-config-context';
import { useOptionalSession } from '@/core/session/session-context';

function PanelIdentity() {
  const { appName, appStage } = useAppConfig();
  return (
    <>
      {appName}{' '}
      <span className="text-body-secondary small">· ambiente {appStage}</span>
    </>
  );
}

function ActiveWorkspaceName() {
  const session = useOptionalSession();
  if (session?.status !== 'ready') {
    return null;
  }
  if (session.refusedWorkspaceId !== undefined) {
    return <div className="ms-3">Nenhum espaço de trabalho aberto</div>;
  }
  if (!session.activeWorkspace) {
    return null;
  }
  return <div className="ms-3">Espaço: {session.activeWorkspace.name}</div>;
}

// WHY: o CFooter renderiza uma div sem landmark; o role dá ao rodapé a semântica de <footer> para leitores de tela.
export function AppFooter() {
  return (
    <CFooter className="px-4 d-print-none" role="contentinfo">
      <div>
        <Suspense fallback={null}>
          <PanelIdentity />
        </Suspense>
      </div>
      <ActiveWorkspaceName />
      <div className="ms-auto">
        Feito por{' '}
        <a href={panelCredit.url} rel="noopener noreferrer" target="_blank">
          {panelCredit.name}
        </a>
      </div>
    </CFooter>
  );
}
