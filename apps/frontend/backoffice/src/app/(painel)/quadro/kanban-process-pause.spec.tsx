import { fireEvent, waitFor, within } from '@testing-library/react';

import { linearPlan } from '@/shared/process/engine-test-plans';

import { announcement } from './board-screen-test-kit';
import {
  activeStepNames,
  freezeClock,
  processSection,
  releaseClock,
  renderRunning,
} from './process-test-kit';

function button(name: string): HTMLElement {
  return within(processSection()).getByRole('button', { name });
}

describe('ServiceKanbanBoard: pausar e retomar o processo de um card', () => {
  beforeEach(freezeClock);
  afterEach(releaseClock);

  it('pausa: tira as ações das etapas, avisa e mostra as etapas paradas só pelo nome', async () => {
    const section = await renderRunning({ plan: linearPlan });

    fireEvent.click(button('Pausar processo'));

    await waitFor(() =>
      expect(announcement()).toBe('Processo Processo pausado.'),
    );
    expect(within(section).getByText(/^Processo pausado desde/)).toBeTruthy();
    expect(activeStepNames()).toEqual([]);
    expect(
      within(section).getByRole('list', { name: 'Etapas paradas na pausa' })
        .textContent,
    ).toBe('a');
    expect(within(section).getByText('Processo pausado.')).toBeTruthy();
  });

  it('retoma: as etapas voltam a aceitar ação', async () => {
    const section = await renderRunning({ plan: linearPlan });
    fireEvent.click(button('Pausar processo'));
    await waitFor(() =>
      expect(announcement()).toBe('Processo Processo pausado.'),
    );

    fireEvent.click(button('Retomar processo'));

    await waitFor(() =>
      expect(announcement()).toBe('Processo Processo retomado.'),
    );
    expect(activeStepNames()).toEqual(['a']);
    expect(within(section).queryByText(/Processo pausado desde/)).toBeNull();
  });
});
