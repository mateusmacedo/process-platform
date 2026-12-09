import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import { memoryDraftStore } from './memory-draft-store-test-kit';
import { sampleProcess } from './model/sample-process';
import { ProcessEditor } from './process-editor';
import { mockReactFlow } from './react-flow-test-setup';
import { openStep, resultOf, simulatorAnswering } from './simulation-test-kit';
import type { ProcessSimulator } from './use-simulation';

mockReactFlow();

async function renderEditor(simulator?: ProcessSimulator) {
  render(
    <ProcessEditor
      initial={sampleProcess}
      store={memoryDraftStore()}
      simulator={simulator}
    />,
  );
  await within(screen.getByLabelText('Canvas do processo')).findByText(
    'Primeira etapa',
  );
}

function simulateButton(): HTMLButtonElement {
  return screen.getByRole('button', { name: 'Simular' }) as HTMLButtonElement;
}

describe('ProcessEditor: simulação', () => {
  it('simula o desenho pelo serviço e fecha a janela', async () => {
    const { api, simulator } = simulatorAnswering(() =>
      resultOf({ open: [openStep({ name: 'Etapa simulada' })] }),
    );
    await renderEditor(simulator);

    fireEvent.click(simulateButton());

    expect(
      await screen.findByRole('heading', { name: 'Etapa simulada' }),
    ).toBeTruthy();
    expect(api.calls).toEqual(['simulateProcess:p-1']);
    fireEvent.click(screen.getByRole('button', { name: 'Fechar' }));
    await waitFor(() =>
      expect(
        screen.queryByRole('heading', { name: 'Simular o processo' }),
      ).toBeNull(),
    );
  });

  it('deixa a simulação desligada quando o editor não tem o serviço', async () => {
    await renderEditor();

    expect(simulateButton().disabled).toBe(true);
  });
});
