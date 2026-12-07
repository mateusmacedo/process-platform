'use client';

import { PANEL_API_OFF_MESSAGE } from '@/shared/api/panel-api';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { BOARD_HREF } from '@/shared/process/run-view-store';

import { RemoteRunDiagram } from './remote-run-diagram';
import { RunUnavailable } from './run-unavailable';

/**
 * Diagrama da execução pedida no endereço (`?ref=<id do quadro>:<id do card>`), com a situação e o desenho lidos da
 * API do painel. Sem a API, não há quadro de onde ler a situação: diz que os quadros precisam dela e oferece a volta.
 */
export function RunDiagram() {
  const api = usePanelApi();
  if (api === null) {
    return (
      <RunUnavailable
        message={PANEL_API_OFF_MESSAGE}
        detail="O diagrama lê a situação da execução no quadro do card."
        backLabel="Voltar ao quadro"
        backHref={BOARD_HREF}
      />
    );
  }
  return <RemoteRunDiagram api={api} />;
}
