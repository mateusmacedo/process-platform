'use client';

import { CFooter } from '@coreui/react';
import { Suspense } from 'react';

import { panelCredit } from '@/core/config/app-config';
import { useAppConfig } from '@/core/config/app-config-context';

function PanelIdentity() {
  const { appName, appStage } = useAppConfig();
  return (
    <>
      {appName}{' '}
      <span className="text-body-secondary small">· ambiente {appStage}</span>
    </>
  );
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
      <div className="ms-auto">
        Feito por{' '}
        <a href={panelCredit.url} rel="noopener noreferrer" target="_blank">
          {panelCredit.name}
        </a>
      </div>
    </CFooter>
  );
}
