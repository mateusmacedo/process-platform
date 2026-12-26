import { render, screen, within } from '@testing-library/react';

import { fakeIncidentActivation } from '@/shared/api/run-api-fake';
import type { StepInstance } from '@/shared/process/step-instance';

import { RunStepInstances } from './run-step-instances';
import { RunStepPanel } from './run-step-panel';
import type { BlockInfo } from './step-details';

const INSTANCES: readonly StepInstance[] = [
  { mode: 'parallel', number: 3, total: 3, item: 'Fornecedor C' },
  { mode: 'parallel', number: 2, total: 3, item: 'Fornecedor B' },
];

const BLOCK: BlockInfo = {
  nodeId: 'cotar',
  name: 'Cotar',
  kindLabel: 'Tarefa humana',
  mark: 'active',
  outOfFlow: false,
  reads: [],
  writes: [],
  incoming: [],
  outgoing: [],
  exceptions: [],
};

function listed(): (string | null)[] {
  const section = screen.getByRole('region', { name: 'Instâncias em curso' });
  return within(section)
    .getAllByRole('listitem')
    .map((item) => item.textContent);
}

describe('RunStepInstances', () => {
  it('não mostra nada sem instância aberta', () => {
    const { container } = render(
      <RunStepInstances instances={[]} progress={{ done: 3, total: 3 }} />,
    );

    expect(container.firstChild).toBeNull();
  });

  it('lista as abertas na ordem dos números, com as contagens', () => {
    render(
      <RunStepInstances
        instances={INSTANCES}
        progress={{ done: 1, total: 3 }}
      />,
    );

    expect(listed()).toEqual([
      'Instância 2 de 3: Fornecedor B',
      'Instância 3 de 3: Fornecedor C',
    ]);
    expect(screen.getByText('2 abertas, 1 encerrada, 3 no total')).toBeTruthy();
  });

  it('conta uma aberta no singular', () => {
    render(
      <RunStepInstances
        instances={[{ mode: 'sequential', number: 1, total: 3 }]}
        progress={{ done: 0, total: 3 }}
      />,
    );

    expect(screen.getByText('1 aberta, 0 encerradas, 3 no total')).toBeTruthy();
  });

  it('fica sem as contagens quando a execução não traz o andamento', () => {
    render(<RunStepInstances instances={INSTANCES} />);

    expect(listed()).toHaveLength(2);
    expect(screen.queryByText(/no total/)).toBeNull();
  });
});

describe('RunStepPanel: etapa que se repete', () => {
  it('mostra as instâncias em curso e diz em qual delas está a intervenção', () => {
    const [third] = INSTANCES;
    render(
      <RunStepPanel
        block={BLOCK}
        details={{
          stepRef: 'cotar',
          name: 'Cotar',
          entries: [],
          events: [],
          instances: INSTANCES,
          incidentWaits: [
            { activation: { ...fakeIncidentActivation(), repetition: third } },
          ],
        }}
        touched={[]}
        onSelectBlock={vi.fn()}
        onOpenStep={vi.fn()}
        onClose={vi.fn()}
      />,
    );

    expect(listed()).toHaveLength(2);
    const incident = screen.getByRole('region', { name: 'Intervenção' });
    expect(
      within(incident).getByText('Instância 3 de 3: Fornecedor C'),
    ).toBeTruthy();
  });
});
