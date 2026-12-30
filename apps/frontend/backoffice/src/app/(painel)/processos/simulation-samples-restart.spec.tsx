import { fireEvent, render, screen } from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import { refusal } from '@/shared/api/process-api-fake';
import { fakeSampleSets } from '@/shared/api/sample-set-fake';

import { SimulationSamples } from './simulation-samples';
import type { SampleSetService } from './use-sample-sets';
import type { SimulationState } from './use-simulation';

const ON = { workspaceId: 'w-1', processId: 'p-1' };

const DOCUMENT = { graph: { nodes: [], edges: [] } } as never;

const SESSION = { permissions: new Set(['processes:update']) } as never;

const ISSUE = { answer: 0, nodeId: null, message: 'Valor ausente.' };

function service(): SampleSetService {
  const api = fakeSampleSets(() => undefined, refusal);
  return {
    list: () => api.listSampleSets(ON),
    read: (sampleSetId) => api.readSampleSet({ ...ON, sampleSetId }),
    create: (write) => api.createSampleSet({ ...ON, ...write }),
    change: (write) => api.changeSampleSet({ ...ON, ...write }),
    remove: (target) => api.removeSampleSet({ ...ON, ...target }),
  };
}

function simulationAt(round: number) {
  return {
    round,
    choosing: false,
    result: { issues: [ISSUE] },
    content: { answers: [{ type: 'complete', step: 's-1', values: {} }] },
    replay: vi.fn(),
  } as unknown as SimulationState;
}

describe('conjunto carregado depois de recomeçar', () => {
  it('não atribui ao conjunto a recusa de uma resposta manual', async () => {
    const samples = service();
    const tree = (round: number) => (
      <SessionProvider value={SESSION}>
        <SimulationSamples
          service={samples}
          document={DOCUMENT}
          simulation={simulationAt(round)}
        />
      </SessionProvider>
    );
    const view = render(tree(0));
    fireEvent.click(
      await screen.findByRole('button', { name: 'Guardar como exemplo' }),
    );
    fireEvent.change(
      screen.getByRole('textbox', { name: 'Nome do conjunto' }),
      { target: { value: 'Feliz' } },
    );
    fireEvent.click(screen.getByRole('button', { name: 'Guardar' }));
    await screen.findByText('Conjunto "Feliz" guardado.');
    fireEvent.click(screen.getByRole('button', { name: 'Carregar' }));
    await screen.findByText(/A resposta 1 do conjunto não foi aceita/);

    view.rerender(tree(1));

    expect(
      screen.queryByText(/A resposta 1 do conjunto não foi aceita/),
    ).toBeNull();
  });
});
