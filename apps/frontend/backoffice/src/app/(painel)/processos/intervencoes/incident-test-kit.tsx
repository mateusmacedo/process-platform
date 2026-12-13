import { succeeded } from '@/shared/api/api-result';
import {
  type FakeRunApi,
  fakeRun,
  fakeRunApi,
} from '@/shared/api/run-api-fake';
import type { IncidentData } from '@/shared/api/run-incident-contract';
import { fakeIncident } from '@/shared/api/run-incident-fake';
import type { DirectoryDetails } from '@/shared/process/workspace-directory';

import { testBoard, testCard } from '../board-reads-test-kit';
import {
  type RunScreen,
  renderRunScreen,
} from '../execucao/run-screen-test-kit';
import { IncidentList } from './incident-list';

/** Os papéis e os membros do espaço, como o `access` os devolve. */
export const DIRECTORY: DirectoryDetails = {
  roles: [
    { id: 'r-dir', name: 'Diretoria' },
    { id: 'r-fin', name: 'Financeiro' },
  ],
  members: [
    { personId: 'person-1', name: 'Ana', email: '', roles: ['r-dir'] },
    { personId: 'person-2', name: 'Bruno', email: '', roles: ['r-fin'] },
  ],
};

/** O falso do `run` com a execução `run-1` ativa e os incidentes dados, abertos. */
export function runsWithIncidents(
  incidents: readonly IncidentData[] = [fakeIncident()],
): FakeRunApi {
  const runs = fakeRunApi([fakeRun()]);
  for (const incident of incidents) {
    runs.putIncident(incident);
  }
  return runs;
}

export interface RenderIncidentsParams {
  readonly runs?: FakeRunApi;
  readonly permissions?: readonly string[];
}

/** A tela "Intervenções" sobre o `run`, o `board`, o `process` e o `access` simulados. */
export function renderIncidents(params: RenderIncidentsParams = {}): RunScreen {
  const workspace = vi.fn(() => Promise.resolve(succeeded(DIRECTORY)));
  return renderRunScreen({
    runs: params.runs ?? runsWithIncidents(),
    boards: [testBoard()],
    cards: [testCard()],
    permissions: params.permissions,
    children: <IncidentList people={{ workspace }} />,
  });
}
