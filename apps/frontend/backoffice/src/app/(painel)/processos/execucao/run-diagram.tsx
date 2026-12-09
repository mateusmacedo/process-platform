'use client';

import { usePanelApi } from '@/shared/api/panel-api-context';

import { RemoteRunDiagram } from './remote-run-diagram';

/**
 * Diagrama da execução pedida no endereço (`?ref=<id do quadro>:<id do card>`), com a situação e o desenho lidos da
 * API do painel.
 */
export function RunDiagram() {
  return <RemoteRunDiagram api={usePanelApi()} />;
}
