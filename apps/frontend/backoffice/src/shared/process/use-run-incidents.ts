import { useEffect, useState } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import type { RunApi } from '@/shared/api/run-api';
import type { RunData } from '@/shared/api/run-contract';
import type { IncidentData } from '@/shared/api/run-incident-contract';

import { incidentActivations } from './incident-wait';

const NO_INCIDENTS: readonly IncidentData[] = [];

/**
 * WHY: o serviço lista os incidentes do workspace, sem filtro por execução; a leitura para na quarta página para um
 * workspace com muitos incidentes abertos não prender a seção de um cartão.
 */
const INCIDENT_PAGES_LIMIT = 4;

interface ReadRunIncidentsParams {
  readonly api: RunApi;
  readonly workspaceId: string;
  readonly runId: string;
}

async function readRunIncidents(
  params: ReadRunIncidentsParams,
): Promise<readonly IncidentData[]> {
  const { api, workspaceId, runId } = params;
  const incidents: IncidentData[] = [];
  let cursor: string | undefined;
  for (let page = 0; page < INCIDENT_PAGES_LIMIT; page += 1) {
    const result = await api.listIncidents({
      workspaceId,
      state: 'open',
      cursor,
    });
    if (!result.ok) {
      return incidents;
    }
    for (const incident of result.value.items) {
      if (incident.runId === runId) {
        incidents.push(incident);
      }
    }
    if (result.value.nextCursor === null) {
      return incidents;
    }
    cursor = result.value.nextCursor;
  }
  return incidents;
}

export interface UseRunIncidentsParams {
  readonly workspaceId: string;
  /** A execução mostrada; sem etapa em incidente, a leitura nem começa. */
  readonly run: RunData | null;
}

/**
 * Os incidentes abertos da execução, para dizer a causa de cada etapa parada. Lê só quando a execução tem etapa em
 * incidente e de novo quando o conjunto dessas etapas muda (uma resolução aplicada, uma etapa nova); a falha da
 * leitura deixa a lista vazia, e a tela cai no texto geral da etapa parada.
 */
export function useRunIncidents(
  params: UseRunIncidentsParams,
): readonly IncidentData[] {
  const { workspaceId, run } = params;
  const { runs: api } = usePanelApi();
  const runId = run?.runId;
  const waiting = run === null ? '' : incidentKeysOf(run);
  const [read, setRead] = useState<readonly IncidentData[]>(NO_INCIDENTS);

  useEffect(() => {
    if (runId === undefined || waiting === '') {
      setRead(NO_INCIDENTS);
      return;
    }
    let current = true;
    void readRunIncidents({ api, workspaceId, runId }).then((incidents) => {
      if (current) {
        setRead(incidents);
      }
    });
    return () => {
      current = false;
    };
  }, [api, workspaceId, runId, waiting]);

  return waiting === '' ? NO_INCIDENTS : read;
}

/** A chave do conjunto de etapas em incidente: muda quando uma sai ou entra, e só então a leitura se repete. */
function incidentKeysOf(run: RunData): string {
  return incidentActivations(run)
    .map((item) => item.incidentId ?? item.activationId)
    .join('|');
}
