import { fireEvent, screen, within } from '@testing-library/react';

import {
  ASKS_ONLY_AFTER,
  type Asking,
  askingAroundFilling,
} from '@/core/session/leaving-test-kit';

import {
  renderIncidents,
  runsWithIncidents,
} from './intervencoes/incident-test-kit';
import { mockReactFlow } from './react-flow-test-setup';
import { renderInbox } from './tarefas/task-inbox-test-kit';
import { renderWorkspace } from './workspace-test-kit';

async function openDialogFrom(button: string | RegExp): Promise<HTMLElement> {
  const [first] = await screen.findAllByRole('button', { name: button });
  fireEvent.click(first);
  return screen.findByRole('dialog');
}

mockReactFlow();

/** Escolhe numa lista uma opção diferente da que veio. */
function askingAroundChoice(field: HTMLElement): Asking {
  const select = field as HTMLSelectElement;
  const other = Array.from(select.options).find(
    (option) => option.value !== '' && option.value !== select.value,
  );
  return askingAroundFilling(select, other?.value ?? '');
}

describe('formulários dos processos avisam antes de se perder', () => {
  it('decisão de uma tarefa', async () => {
    renderInbox();
    const dialog = await openDialogFrom('Decidir: Revisar contrato');

    expect(
      askingAroundFilling(
        within(dialog).getByLabelText(/Parecer/),
        'De acordo',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('prioridade de uma tarefa', async () => {
    renderInbox({
      permissions: ['tasks:read', 'tasks:complete', 'tasks:assign'],
    });
    const dialog = await openDialogFrom('Alterar prioridade: Revisar contrato');
    expect(
      askingAroundChoice(within(dialog).getByLabelText('Prioridade')),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('resolução de uma intervenção', async () => {
    renderIncidents({ runs: runsWithIncidents() });
    const dialog = await openDialogFrom(
      'Resolver a intervenção de Revisar contrato',
    );

    expect(
      askingAroundChoice(within(dialog).getByLabelText('O que fazer')),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('nome de um processo novo', async () => {
    await renderWorkspace();
    const dialog = await openDialogFrom('Novo processo');

    expect(
      askingAroundFilling(
        within(dialog).getByLabelText('Nome do processo'),
        'Compras',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('novo nome do processo', async () => {
    await renderWorkspace();
    const dialog = await openDialogFrom('Renomear processo');

    expect(
      askingAroundFilling(
        within(dialog).getByLabelText('Nome do processo'),
        'Compras diretas',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });
});
