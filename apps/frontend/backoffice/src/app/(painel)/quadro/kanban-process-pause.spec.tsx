import { act, fireEvent, within } from '@testing-library/react';

import { linearPlan } from '@/shared/process/engine-test-plans';

import {
  activeStepNames,
  freezeClock,
  processSection,
  releaseClock,
  renderRunning,
} from './process-test-kit';
import { announcement } from './stored-board-test-kit';

function button(name: string): HTMLElement {
  return within(processSection()).getByRole('button', { name });
}

describe('KanbanBoard: pausar e retomar o processo de um card', () => {
  beforeEach(freezeClock);
  afterEach(releaseClock);

  it('pausa: tira as ações das etapas, avisa e mostra as etapas paradas só pelo nome', async () => {
    const section = await renderRunning(linearPlan);

    fireEvent.click(button('Pausar processo'));
    await act(() => Promise.resolve());

    expect(within(section).getByText(/^Processo pausado desde/)).toBeTruthy();
    expect(activeStepNames()).toEqual([]);
    expect(
      within(section).getByRole('list', { name: 'Etapas paradas na pausa' })
        .textContent,
    ).toBe('a');
    expect(announcement()).toBe('Processo Processo pausado.');
    expect(within(section).getByText('Processo pausado.')).toBeTruthy();
  });

  it('retoma: as etapas voltam a aceitar ação', async () => {
    const section = await renderRunning(linearPlan);
    fireEvent.click(button('Pausar processo'));
    await act(() => Promise.resolve());

    fireEvent.click(button('Retomar processo'));
    await act(() => Promise.resolve());

    expect(activeStepNames()).toEqual(['a']);
    expect(within(section).queryByText(/Processo pausado desde/)).toBeNull();
    expect(announcement()).toBe('Processo Processo retomado.');
  });
});
