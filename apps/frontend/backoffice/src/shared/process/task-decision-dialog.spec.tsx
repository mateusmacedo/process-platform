import { fireEvent, render, screen, within } from '@testing-library/react';

import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  type FakeTaskApi,
  fakeTask,
  fakeTaskApi,
} from '@/shared/api/task-api-fake';
import type { TaskData } from '@/shared/api/task-contract';

import { TaskDecisionDialog } from './task-decision-dialog';

const INCLUSIVE = fakeTask({
  taskId: 'run-1.a-1',
  stepName: 'Escolher frentes',
  nodeKind: 'inclusive-split',
  resolution: 'choose',
  choices: [
    { id: 'x-1', name: 'Jurídico' },
    { id: 'x-2', name: 'Financeiro' },
  ],
  fields: [
    { id: 'f-1', label: 'Valor', type: 'number', required: false },
    { id: 'f-2', label: 'Urgente', type: 'checkbox', required: true },
    { id: 'f-3', label: 'Motivo', type: 'long-text', required: false },
    {
      id: 'f-4',
      label: 'Área',
      type: 'choice',
      required: false,
      options: ['A', 'B'],
    },
    { id: 'f-5', label: 'Entrega', type: 'date', required: false },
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

function confirm(dialog: HTMLElement): void {
  fireEvent.click(
    within(dialog).getByRole('button', { name: 'Seguir pelo caminho' }),
  );
}

describe('TaskDecisionDialog', () => {
  it('na decisão inclusiva, segue por todos os caminhos marcados, com os valores de cada tipo de campo', async () => {
    const { tasks, onDecided, dialog } = await renderDialog(INCLUSIVE);

    fireEvent.click(within(dialog).getByLabelText('Jurídico'));
    fireEvent.click(within(dialog).getByLabelText('Financeiro'));
    fireEvent.click(within(dialog).getByLabelText('Urgente'));
    fireEvent.change(within(dialog).getByLabelText('Valor'), {
      target: { value: '12.5' },
    });
    fireEvent.change(within(dialog).getByLabelText('Área'), {
      target: { value: 'B' },
    });
    fireEvent.change(within(dialog).getByLabelText('Motivo'), {
      target: { value: 'Contrato grande' },
    });
    fireEvent.change(within(dialog).getByLabelText('Entrega'), {
      target: { value: '2026-12-20' },
    });
    confirm(dialog);

    await vi.waitFor(() => expect(onDecided).toHaveBeenCalled());
    expect(tasks.decisions[0]).toMatchObject({
      action: 'choose',
      exits: ['x-1', 'x-2'],
      values: {
        'f-1': 12.5,
        'f-2': true,
        'f-3': 'Contrato grande',
        'f-4': 'B',
        'f-5': '2026-12-20',
      },
    });
  });

  it('começa os campos com os valores iniciais que o processo calculou', async () => {
    const { tasks, onDecided, dialog } = await renderDialog({
      ...INCLUSIVE,
      initialValues: { 'f-1': '1000', 'f-2': true, 'f-4': 'A' },
    });

    const amount = within(dialog).getByLabelText('Valor') as HTMLInputElement;
    const urgent = within(dialog).getByLabelText('Urgente') as HTMLInputElement;
    const area = within(dialog).getByLabelText('Área') as HTMLSelectElement;
    expect(amount.value).toBe('1000');
    expect(urgent.checked).toBe(true);
    expect(area.value).toBe('A');
    fireEvent.click(within(dialog).getByLabelText('Jurídico'));
    confirm(dialog);

    await vi.waitFor(() => expect(onDecided).toHaveBeenCalled());
    expect(tasks.decisions[0]).toMatchObject({
      action: 'choose',
      exits: ['x-1'],
      values: { 'f-1': 1000, 'f-2': true, 'f-4': 'A' },
    });
  });

  it('pede o campo obrigatório e o caminho antes de enviar', async () => {
    const { tasks, dialog } = await renderDialog(INCLUSIVE);

    confirm(dialog);
    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Preencha: Urgente.',
    );

    fireEvent.click(within(dialog).getByLabelText('Urgente'));
    confirm(dialog);
    expect(
      await within(dialog).findByText(
        'Escolha o caminho por onde o processo segue.',
      ),
    ).toBeTruthy();
    expect(tasks.decisions).toEqual([]);
  });

  it('desmarcar um caminho tira ele da escolha', async () => {
    const { tasks, dialog } = await renderDialog(
      fakeTask({
        ...INCLUSIVE,
        fields: [],
      }),
    );

    fireEvent.click(within(dialog).getByLabelText('Jurídico'));
    fireEvent.click(within(dialog).getByLabelText('Financeiro'));
    fireEvent.click(within(dialog).getByLabelText('Jurídico'));
    confirm(dialog);

    await vi.waitFor(() => expect(tasks.decisions).toHaveLength(1));
    expect(tasks.decisions[0]?.exits).toEqual(['x-2']);
  });

  it('sem tarefa, não mostra a janela', () => {
    render(
      <TaskDecisionDialog
        task={null}
        workspaceId="w-1"
        onClose={vi.fn()}
        onDecided={vi.fn()}
      />,
    );

    expect(screen.queryByRole('dialog')).toBeNull();
  });
});
