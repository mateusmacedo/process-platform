import { fireEvent, render, screen, within } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  type FakeTaskApi,
  fakeTask,
  fakeTaskApi,
} from '@/shared/api/task-api-fake';
import type { TaskData } from '@/shared/api/task-contract';

import { MAX_LIST_ITEMS } from './item-values';
import { TaskDecisionDialog } from './task-decision-dialog';

const AMOUNTS = fakeTask({
  taskId: 'run-1.a-1',
  stepName: 'Contar itens',
  resolution: 'complete',
  choices: [],
  fields: [
    {
      id: 'f-q',
      label: 'Quantidades',
      type: 'list',
      itemType: 'number',
      required: true,
    },
  ],
});

interface Rendered {
  readonly tasks: FakeTaskApi;
  readonly onDecided: ReturnType<typeof vi.fn>;
  readonly dialog: HTMLElement;
}

async function renderDialog(task: TaskData): Promise<Rendered> {
  const tasks = fakeTaskApi([task]);
  const onDecided = vi.fn();
  render(
    <PanelApiProvider value={{ tasks } as unknown as PanelApi}>
      <TaskDecisionDialog
        task={task}
        workspaceId="w-1"
        onClose={vi.fn()}
        onDecided={onDecided}
      />
    </PanelApiProvider>,
  );
  const dialog = await screen.findByRole('dialog', {
    name: `Decidir: ${task.stepName}`,
  });
  return { tasks, onDecided, dialog };
}

function complete(dialog: HTMLElement): void {
  fireEvent.click(
    within(dialog).getByRole('button', { name: 'Concluir etapa' }),
  );
}

function item(dialog: HTMLElement, position: number): HTMLInputElement {
  return within(dialog).getByLabelText<HTMLInputElement>(
    `Quantidades, item ${position}`,
  );
}

describe('TaskDecisionDialog: lista de valores', () => {
  it('começa pelas linhas calculadas, acrescenta e tira linhas e envia a lista sem as linhas em branco', async () => {
    const { tasks, onDecided, dialog } = await renderDialog({
      ...AMOUNTS,
      initialValues: { 'f-q': ['1', '2'] },
    });

    expect(item(dialog, 1).value).toBe('1');
    expect(item(dialog, 1).type).toBe('number');
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Acrescentar item' }),
    );
    fireEvent.change(item(dialog, 3), { target: { value: '3.5' } });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Acrescentar item' }),
    );
    fireEvent.click(
      within(dialog).getByRole('button', {
        name: 'Tirar o item 1 de Quantidades',
      }),
    );
    complete(dialog);

    await vi.waitFor(() => expect(onDecided).toHaveBeenCalled());
    expect(tasks.decisions[0]).toMatchObject({
      action: 'complete',
      values: { 'f-q': [2, 3.5] },
    });
  });

  it('pede a lista obrigatória sem nenhuma linha preenchida', async () => {
    const { tasks, dialog } = await renderDialog(AMOUNTS);

    expect(item(dialog, 1).value).toBe('');
    complete(dialog);

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Preencha: Quantidades.',
    );
    expect(tasks.decisions).toEqual([]);
  });

  it('mostra a recusa da rota de decisão para a lista', async () => {
    const { tasks, dialog } = await renderDialog({
      ...AMOUNTS,
      initialValues: { 'f-q': ['4'] },
    });
    tasks.failNext(
      'decideTask',
      failed({
        kind: 'invalid',
        status: 400,
        problem: {
          type: 'invalid_input',
          title: 'A lista do campo f-q aceita até 100 itens.',
          status: 400,
        },
      }),
    );

    complete(dialog);

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'A etapa não aceitou a decisão. Confira e tente de novo. A lista do campo f-q aceita até 100 itens.',
    );
  });

  it('para de acrescentar linhas em 100 itens', async () => {
    const full = Array.from({ length: MAX_LIST_ITEMS }, (_, n) => `${n + 1}`);
    const { dialog } = await renderDialog({
      ...AMOUNTS,
      initialValues: { 'f-q': full },
    });

    const add = within(dialog).getByRole<HTMLButtonElement>('button', {
      name: 'Acrescentar item',
    });
    expect(add.disabled).toBe(true);
    expect(
      within(dialog).getByText('A lista chegou a 100 itens, o máximo.'),
    ).toBeTruthy();
  });
});
