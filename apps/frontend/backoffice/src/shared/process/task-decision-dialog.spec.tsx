import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  type FakeTaskApi,
  fakeTask,
  fakeTaskApi,
} from '@/shared/api/task-api-fake';
import type { TaskData } from '@/shared/api/task-contract';

import { CONDITIONAL_FIELDS, rulesLoad } from './form-rule-test-kit';
import { TaskDecisionDialog } from './task-decision-dialog';

vi.mock('@/shared/process/cel-form-rules', async (importOriginal) => {
  const kit = await import('@/shared/process/form-rule-test-kit');
  return kit.stallableCelRules(await importOriginal());
});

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

describe('TaskDecisionDialog: compensação', () => {
  const COMPENSATION = fakeTask({
    taskId: 'run-1.a-9',
    stepName: 'Desfazer: Revisar contrato',
    nodeKind: 'compensation',
    description: 'Cancelar a reserva no sistema de compras.',
  });

  async function renderCompensation(task: TaskData) {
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
      name: task.stepName,
    });
    return { tasks, onDecided, dialog };
  }

  it('chama a janela pelo nome da tarefa, diz o tipo e mostra a descrição', async () => {
    const { dialog } = await renderCompensation(COMPENSATION);

    expect(within(dialog).getByText(/Compensação, na versão 1/)).toBeTruthy();
    expect(
      within(dialog).getByText('Cancelar a reserva no sistema de compras.'),
    ).toBeTruthy();
  });

  it('conclui a compensação sem campos, só com a observação', async () => {
    const { tasks, onDecided, dialog } = await renderCompensation(COMPENSATION);

    fireEvent.change(within(dialog).getByLabelText('Observação'), {
      target: { value: 'Reserva cancelada.' },
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Concluir compensação' }),
    );

    await vi.waitFor(() => expect(onDecided).toHaveBeenCalledTimes(1));
    expect(tasks.decisions).toMatchObject([
      { taskId: 'run-1.a-9', action: 'complete', note: 'Reserva cancelada.' },
    ]);
  });

  it('a tarefa sem descrição não mostra o parágrafo', async () => {
    const { dialog } = await renderCompensation({
      ...COMPENSATION,
      description: undefined,
    });

    expect(
      within(dialog).queryByText('Cancelar a reserva no sistema de compras.'),
    ).toBeNull();
  });

  it('a tarefa comum segue com o título "Decidir:" e o botão de antes', async () => {
    const { dialog } = await renderDialog(
      fakeTask({ stepName: 'Revisar', nodeKind: 'human-task' }),
    );

    expect(
      within(dialog).getByRole('button', { name: 'Concluir etapa' }),
    ).toBeTruthy();
  });
});

describe('TaskDecisionDialog com regra de exibição', () => {
  const task = fakeTask({
    taskId: 'run-1.a-9',
    stepName: 'Cadastrar',
    fields: CONDITIONAL_FIELDS,
  });

  function choose(dialog: HTMLElement, value: string): void {
    fireEvent.change(within(dialog).getByLabelText('Tipo'), {
      target: { value },
    });
  }

  function conclude(dialog: HTMLElement): HTMLButtonElement {
    return within(dialog).getByRole('button', {
      name: 'Concluir etapa',
    }) as HTMLButtonElement;
  }

  async function renderReady() {
    const rendered = await renderDialog(task);
    await waitFor(() => expect(conclude(rendered.dialog).disabled).toBe(false));
    return rendered;
  }

  afterEach(() => {
    rulesLoad.stall = undefined;
  });

  it('mostra o campo conforme a resposta e devolve o que foi digitado quando ele reaparece', async () => {
    const { dialog } = await renderReady();
    expect(within(dialog).queryByLabelText('CNPJ')).toBeNull();

    choose(dialog, 'PJ');
    fireEvent.change(within(dialog).getByLabelText('CNPJ'), {
      target: { value: '11222333000181' },
    });
    expect(
      within(dialog).getByText('Campo CNPJ incluído no formulário.'),
    ).toBeDefined();

    choose(dialog, 'PF');
    expect(within(dialog).queryByLabelText('CNPJ')).toBeNull();

    choose(dialog, 'PJ');
    expect(
      (within(dialog).getByLabelText('CNPJ') as HTMLInputElement).value,
    ).toBe('11222333000181');
  });

  it('não cobra nem envia o campo oculto, e envia os outros pelo id', async () => {
    const { tasks, onDecided, dialog } = await renderReady();
    choose(dialog, 'PJ');
    fireEvent.change(within(dialog).getByLabelText('CNPJ'), {
      target: { value: '1' },
    });
    choose(dialog, 'PF');

    fireEvent.click(conclude(dialog));

    await waitFor(() => expect(onDecided).toHaveBeenCalled());
    expect(tasks.decisions[0].values).toEqual({ 'f-1': 'PF' });
  });

  it('segura a conclusão enquanto as regras carregam', async () => {
    rulesLoad.stall = 'pending';
    const { dialog } = await renderDialog(task);

    expect(conclude(dialog).disabled).toBe(true);
    expect(within(dialog).getByText(/Carregando as regras/)).toBeDefined();
  });

  it('avisa a falha do carregamento e libera depois de tentar de novo', async () => {
    rulesLoad.stall = 'failed';
    const { dialog } = await renderDialog(task);
    const retry = await within(dialog).findByRole('button', {
      name: 'Tentar de novo',
    });
    expect(within(dialog).getByRole('alert')).toBeDefined();
    expect(conclude(dialog).disabled).toBe(true);

    rulesLoad.stall = undefined;
    fireEvent.click(retry);

    await waitFor(() => expect(conclude(dialog).disabled).toBe(false));
  });
});

describe('TaskDecisionDialog: grupo', () => {
  const task = fakeTask({
    taskId: 'run-1.a-2',
    stepName: 'Cadastrar sócios',
    resolution: 'complete',
    fields: [
      {
        id: 'g',
        label: 'Sócios',
        type: 'group',
        required: true,
        fields: [
          { id: 's1', label: 'Nome', type: 'text', required: true },
          { id: 's2', label: 'Cota', type: 'number', required: false },
        ],
      },
    ],
  });

  function conclude(dialog: HTMLElement): void {
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Concluir etapa' }),
    );
  }

  it('cobra o subcampo na linha e envia os números como números', async () => {
    const { tasks, onDecided, dialog } = await renderDialog(task);
    const form = within(dialog);
    fireEvent.change(
      form.getByRole('spinbutton', { name: 'Sócios, linha 1, Cota' }),
      {
        target: { value: '60' },
      },
    );

    conclude(dialog);

    expect(
      form
        .getByRole('textbox', { name: 'Sócios, linha 1, Nome' })
        .getAttribute('aria-invalid'),
    ).toBe('true');
    expect(
      await form.findByText('Preencha: Sócios, linha 1: Nome.'),
    ).toBeDefined();

    fireEvent.change(
      form.getByRole('textbox', { name: 'Sócios, linha 1, Nome' }),
      {
        target: { value: 'Ana' },
      },
    );
    fireEvent.click(form.getByRole('button', { name: 'Adicionar linha' }));
    conclude(dialog);
    await waitFor(() => expect(onDecided).toHaveBeenCalled());
    expect(tasks.decisions.at(-1)?.values).toEqual({
      g: [{ s1: 'Ana', s2: 60 }],
    });
  });
});

describe('TaskDecisionDialog com campo de arquivo', () => {
  const task = fakeTask({
    taskId: 'run-1.a-2',
    stepName: 'Enviar contrato',
    resolution: 'complete',
    fields: [
      {
        id: 'a1',
        label: 'Contrato',
        type: 'file',
        required: true,
        file: { types: ['pdf'], maxBytes: 1000 },
      },
    ],
  });

  it('envia o arquivo ao escolher e manda só o fileId na decisão', async () => {
    const { tasks, dialog } = await renderDialog(task);

    await act(async () =>
      fireEvent.change(within(dialog).getByLabelText('Contrato'), {
        target: { files: [new File(['abc'], 'a.pdf')] },
      }),
    );
    await within(dialog).findByText('Arquivo enviado: a.pdf (3 B).');
    await act(async () =>
      fireEvent.click(
        within(dialog).getByRole('button', { name: 'Concluir etapa' }),
      ),
    );

    expect(tasks.uploads).toHaveLength(1);
    expect(tasks.decisions[0]?.values).toEqual({ a1: 'file-1' });
  });

  it('segura a conclusão enquanto o envio corre', async () => {
    const { dialog } = await renderDialog(task);
    vi.spyOn(FileReader.prototype, 'readAsDataURL').mockImplementation(
      () => undefined,
    );

    await act(async () =>
      fireEvent.change(within(dialog).getByLabelText('Contrato'), {
        target: { files: [new File(['abc'], 'a.pdf')] },
      }),
    );

    expect(
      within(dialog).getByText(
        'Aguarde o envio do arquivo terminar para concluir.',
      ),
    ).toBeTruthy();
    const conclude = within(dialog).getByRole('button', {
      name: 'Concluir etapa',
    });
    expect((conclude as HTMLButtonElement).disabled).toBe(true);
    vi.restoreAllMocks();
  });
});
