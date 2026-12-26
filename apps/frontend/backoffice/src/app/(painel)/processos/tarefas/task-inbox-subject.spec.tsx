import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { fakeTask, fakeTaskApi } from '@/shared/api/task-api-fake';
import { PURCHASE_DATA } from '@/shared/api/task-brief-test-kit';

import { renderInbox, row } from './task-inbox-test-kit';

const SUBJECT = 'Compra de Notebook';
const STEP = 'Aprovar compra';

const APPROVAL = fakeTask({
  taskId: 'run-1.a-1',
  stepName: STEP,
  subject: SUBJECT,
  processData: PURCHASE_DATA,
});

/** A primeira célula da linha, com o assunto e o que vem embaixo dele. */
async function subjectCell(text: RegExp): Promise<HTMLElement> {
  await screen.findAllByText(text);
  return within(row(text)).getByRole('rowheader');
}

describe('TaskInbox: assunto da tarefa', () => {
  it('mostra o assunto e, embaixo, o nome da etapa', async () => {
    renderInbox({ tasks: fakeTaskApi([APPROVAL]) });

    const cell = await subjectCell(/Compra de Notebook/);

    expect(cell.textContent).toBe(`${SUBJECT}${STEP}`);
  });

  it('não repete o nome da etapa na tarefa sem assunto próprio', async () => {
    renderInbox({ tasks: fakeTaskApi([fakeTask({ stepName: STEP })]) });

    const cell = await subjectCell(/Aprovar compra/);

    expect(cell.textContent).toBe(STEP);
  });

  it('mantém o item do "para cada" embaixo do assunto', async () => {
    const task = { ...APPROVAL, item: { index: 0, value: 'Notebook' } };
    renderInbox({ tasks: fakeTaskApi([task]) });

    const cell = await subjectCell(/Compra de Notebook/);

    expect(cell.textContent).toBe(`${SUBJECT}${STEP}Item 1: Notebook`);
  });

  it('mostra qual instância é e a linha do grupo com a chave de cada valor', async () => {
    const item = { nome: 'Gráfica Sul', urgente: true, ativo: false };
    const task = {
      ...APPROVAL,
      repetition: { mode: 'parallel', number: 2, total: 3, item } as const,
    };
    renderInbox({ tasks: fakeTaskApi([task]) });

    const cell = await subjectCell(/Compra de Notebook/);

    expect(cell.textContent).toBe(
      `${SUBJECT}${STEP}Instância 2 de 3, nome: Gráfica Sul, urgente: Sim, ativo: Não`,
    );
  });

  it('dá nome às ações, à janela e ao aviso pelo assunto', async () => {
    const tasks = fakeTaskApi([APPROVAL]);
    renderInbox({ tasks });

    const decide = `Decidir: ${SUBJECT}`;
    fireEvent.click(await screen.findByRole('button', { name: decide }));
    const dialog = await screen.findByRole('dialog', { name: decide });
    expect(
      await within(dialog).findByRole('button', { name: 'Cotar preços' }),
    ).toBeTruthy();
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Concluir etapa' }),
    );

    await waitFor(() => expect(tasks.decisions).toHaveLength(1));
    expect(
      await screen.findByText(`${SUBJECT}: Decisão gravada.`, { exact: false }),
    ).toBeTruthy();
  });

  it('avisa pelo assunto quem assume a tarefa', async () => {
    renderInbox({ tasks: fakeTaskApi([APPROVAL]) });

    fireEvent.click(
      await screen.findByRole('button', { name: `Assumir: ${SUBJECT}` }),
    );

    expect(
      await screen.findByText(`${SUBJECT}: tarefa assumida.`, { exact: false }),
    ).toBeTruthy();
  });
});
