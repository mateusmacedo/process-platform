import { fireEvent, screen, within } from '@testing-library/react';

import { expectAsksOnceFilled } from '@/core/session/leaving-test-kit';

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
function expectAsksOnceChosen(field: HTMLElement): void {
  const select = field as HTMLSelectElement;
  const other = Array.from(select.options).find(
    (option) => option.value !== '' && option.value !== select.value,
  );
  expectAsksOnceFilled(select, other?.value ?? '');
}

describe('formulários dos processos avisam antes de se perder', () => {
  it('decisão de uma tarefa', async () => {
    renderInbox();
    const dialog = await openDialogFrom('Decidir: Revisar contrato');

    expectAsksOnceFilled(within(dialog).getByLabelText(/Parecer/), 'De acordo');
  });

  it('prioridade de uma tarefa', async () => {
    renderInbox({
      permissions: ['tasks:read', 'tasks:complete', 'tasks:assign'],
    });
    const dialog = await openDialogFrom('Alterar prioridade: Revisar contrato');
    expectAsksOnceChosen(within(dialog).getByLabelText('Prioridade'));
  });

  it('resolução de uma intervenção', async () => {
    renderIncidents({ runs: runsWithIncidents() });
    const dialog = await openDialogFrom(
      'Resolver a intervenção de Revisar contrato',
    );

    expectAsksOnceChosen(within(dialog).getByLabelText('O que fazer'));
  });

  it('nome de um processo novo', async () => {
    await renderWorkspace();
    const dialog = await openDialogFrom('Novo processo');

    expectAsksOnceFilled(
      within(dialog).getByLabelText('Nome do processo'),
      'Compras',
    );
  });

  it('novo nome do processo', async () => {
    await renderWorkspace();
    const dialog = await openDialogFrom('Renomear processo');

    expectAsksOnceFilled(
      within(dialog).getByLabelText('Nome do processo'),
      'Compras diretas',
    );
  });
});
