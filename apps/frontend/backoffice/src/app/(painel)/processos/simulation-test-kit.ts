import {
  type FakeProcessApi,
  fakeProcessApi,
  type SimulationResponder,
} from '@/shared/api/process-api-fake';
import type {
  OpenStep,
  OpenTimes,
  SimulationResult,
} from '@/shared/api/process-simulation-contract';
import type { ProcessSimulator } from './use-simulation';

export const SIMULATED_PROCESS = 'p-1';

const NO_TIMES: OpenTimes = {
  dueIn: null,
  deadline: null,
  duration: null,
  until: null,
};

/** Uma etapa aberta que espera uma pessoa concluir; cada teste muda o que importa para ele. */
export function openStep(overrides: Partial<OpenStep> = {}): OpenStep {
  return {
    token: 't1',
    step: 'a',
    kind: 'task',
    name: 'Etapa A',
    state: 'pending',
    waiting: 'person',
    resolution: 'complete',
    choices: [],
    multiple: false,
    exceptions: [],
    boundaryTimers: [],
    fields: [],
    initialValues: {},
    times: NO_TIMES,
    ...overrides,
  };
}

/** O resultado de uma simulação em andamento, sem etapa aberta nem trilha. */
export function resultOf(
  overrides: Partial<SimulationResult> = {},
): SimulationResult {
  return {
    status: 'running',
    outcome: null,
    applied: 0,
    trail: [],
    open: [],
    states: new Map(),
    takenExits: new Set(),
    issues: [],
    correlations: [],
    ...overrides,
  };
}

export interface SimulatorKit {
  /** O serviço simulado, com o registro das chamadas. */
  readonly api: FakeProcessApi;
  readonly simulator: ProcessSimulator;
}

/** O simulador do editor sobre o serviço simulado, que responde com o que `respond` calcular. */
export function simulatorAnswering(respond: SimulationResponder): SimulatorKit {
  const api = fakeProcessApi([{ id: SIMULATED_PROCESS, name: 'Compra' }]);
  api.respondSimulation(respond);
  return {
    api,
    simulator: (body) =>
      api.simulateProcess({
        workspaceId: 'w-1',
        processId: SIMULATED_PROCESS,
        ...body,
      }),
  };
}
