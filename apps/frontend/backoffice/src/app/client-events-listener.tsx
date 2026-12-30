'use client';

import { useEffect, useRef } from 'react';

import { routeTitles } from '@/layout/routes';
import { screenRouteOf } from '@/shared/api/client-event-routes';
import {
  activateReporter,
  createClientEventReporter,
  reportScriptError,
} from '@/shared/api/client-events';

const PANEL_ROUTES = Object.keys(routeTitles);

/** A versão que vai no relato quando a tela inteira caiu antes de a configuração chegar. */
const UNKNOWN_VERSION = 'unknown';

/**
 * WHY: a tela de falha do layout raiz sai do provedor da configuração junto com o resto; ela relata com a versão que
 * esta aba já conhecia.
 */
let lastKnownVersion = UNKNOWN_VERSION;

function currentScreenRoute(path = window.location.pathname): string {
  return screenRouteOf(path, PANEL_ROUTES);
}

/**
 * NOTE: o evento sem o objeto do erro não diz nada a quem opera: é o aviso do navegador sobre o `ResizeObserver` ou o
 * erro de um script de outra origem, que ele esconde.
 */
function onScriptError(event: ErrorEvent): void {
  if (event.error !== null && event.error !== undefined) {
    reportScriptError(event.error);
  }
}

function onUnhandledRejection(event: PromiseRejectionEvent): void {
  reportScriptError(event.reason);
}

/** Liga o relato e a escuta da aba; a função devolvida desfaz os dois. */
function listen(
  appVersion: string,
  workspaceId: () => string | undefined,
): () => void {
  const reporter = createClientEventReporter({
    appVersion,
    screenRoute: currentScreenRoute,
    workspaceId,
  });
  const deactivate = activateReporter(reporter);
  window.addEventListener('error', onScriptError);
  window.addEventListener('unhandledrejection', onUnhandledRejection);
  window.addEventListener('pagehide', reporter.leave);
  return () => {
    window.removeEventListener('error', onScriptError);
    window.removeEventListener('unhandledrejection', onUnhandledRejection);
    window.removeEventListener('pagehide', reporter.leave);
    deactivate();
  };
}

export interface ClientEventsListenerProps {
  /** A versão do painel; sem ela, vale a última que esta aba conheceu. */
  readonly appVersion?: string;
  /** O workspace em uso, para a linha do log dizer de quem é a tela. */
  readonly workspaceId?: string;
}

/** Relata ao BFF os erros que só o navegador vê, enquanto estiver montado. Não desenha nada. */
export function ClientEventsListener({
  appVersion,
  workspaceId,
}: Readonly<ClientEventsListenerProps>) {
  const current = useRef(workspaceId);

  useEffect(() => {
    current.current = workspaceId;
  }, [workspaceId]);

  useEffect(() => {
    lastKnownVersion = appVersion ?? lastKnownVersion;
    return listen(lastKnownVersion, () => current.current);
  }, [appVersion]);

  return null;
}
