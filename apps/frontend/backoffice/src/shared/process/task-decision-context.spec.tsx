import { fireEvent, render, screen, within } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  type FakeTaskApi,
  fakeTask,
  fakeTaskApi,
} from '@/shared/api/task-api-fake';
import { PURCHASE_DATA } from '@/shared/api/task-brief-test-kit';
import type { TaskData } from '@/shared/api/task-contract';

import { TaskDecisionDialog } from './task-decision-dialog';

const APPROVAL = fakeTask({
  stepName: 'Aprovar compra',
  subject: 'Compra de Notebook',
  nodeKind: 'approval',
  resolution: 'choose',
  choices: [
    { id: 'approved', name: 'Aprovado' },
    { id: 'rejected', name: 'Reprovado' },
  ],
  fields: [],
  instructions: 'Confira o orçamento.\nDepois, decida.',
  expectedResult: 'Compra aprovada ou recusada.',
});

interface DialogParams {
  readonly tasks: FakeTaskApi;
  readonly task: TaskData;
  readonly onDecided?: () => void;
}

function decision({ tasks, task, onDecided = vi.fn() }: DialogParams) {
  return (
    <PanelApiProvider value={{ tasks } as unknown as PanelApi}>
      <TaskDecisionDialog
        task={task}
        workspaceId="w-1"
        onClose={vi.fn()}
        onDecided={onDecided}
      />
    </PanelApiProvider>
  );
}

function openDialog(title: string): Promise<HTMLElement> {
  return screen.findByRole('dialog', { name: title });
}

/** Se o primeiro elemento vem antes do segundo na leitura da tela. */
function comesBefore(first: HTMLElement, second: HTMLElement): boolean {
  const order = first.compareDocumentPosition(second);
  return (order & Node.DOCUMENT_POSITION_FOLLOWING) !== 0;
}

describe('TaskDecisionDialog: o que orienta a decisão', () => {
  it('mostra o assunto no título, a etapa, as instruções e o resultado esperado', async () => {
    render(decision({ tasks: fakeTaskApi([APPROVAL]), task: APPROVAL }));

    const dialog = await openDialog('Decidir: Compra de Notebook');

    expect(within(dialog).getByText('Etapa: Aprovar compra')).toBeDefined();
    expect(within(dialog).getByText('Instruções')).toBeDefined();
    expect(within(dialog).getByText(/Confira o orçamento\./)).toBeDefined();
    expect(within(dialog).getByText('Resultado esperado')).toBeDefined();
    expect(
      within(dialog).getByText('Compra aprovada ou recusada.'),
    ).toBeDefined();
  });

  it('segue a ordem instruções, resultado esperado, formulário e dados do processo', async () => {
    render(decision({ tasks: fakeTaskApi([APPROVAL]), task: APPROVAL }));
    const dialog = await openDialog('Decidir: Compra de Notebook');

    const instructions = within(dialog).getByText('Instruções');
    const expected = within(dialog).getByText('Resultado esperado');
    const form = within(dialog).getByLabelText('Caminho');
    const data = within(dialog).getByText('Dados do processo');

    expect(comesBefore(instructions, expected)).toBe(true);
    expect(comesBefore(expected, form)).toBe(true);
    expect(comesBefore(form, data)).toBe(true);
  });

  it('deixa de fora o que a tarefa antiga não tem e usa o nome da etapa no título', async () => {
    const old = fakeTask({ stepName: 'Aprovar compra' });
    render(decision({ tasks: fakeTaskApi([old]), task: old }));

    const dialog = await openDialog('Decidir: Aprovar compra');

    expect(within(dialog).queryByText(/^Etapa:/)).toBeNull();
    expect(within(dialog).queryByText('Instruções')).toBeNull();
    expect(within(dialog).queryByText('Resultado esperado')).toBeNull();
    expect(
      await within(dialog).findByText(
        'Esta tarefa não traz dados do processo.',
      ),
    ).toBeDefined();
  });

  it('mantém o que a pessoa digitou quando os dados do processo chegam', async () => {
    const tasks = fakeTaskApi([{ ...APPROVAL, processData: PURCHASE_DATA }]);
    render(decision({ tasks, task: APPROVAL }));
    const dialog = await openDialog('Decidir: Compra de Notebook');
    const note =
      within(dialog).getByLabelText<HTMLTextAreaElement>('Observação');

    fireEvent.change(note, { target: { value: 'Dentro do orçamento' } });
    await within(dialog).findByRole('button', { name: 'Cotar preços' });

    expect(note.isConnected).toBe(true);
    expect(note.value).toBe('Dentro do orçamento');
  });

  it('grava a decisão mesmo com a falha na leitura dos dados', async () => {
    const tasks = fakeTaskApi([APPROVAL]);
    vi.spyOn(tasks, 'viewTask').mockResolvedValue(failed({ kind: 'server' }));
    const onDecided = vi.fn();
    render(decision({ tasks, task: APPROVAL, onDecided }));
    const dialog = await openDialog('Decidir: Compra de Notebook');
    await within(dialog).findByText(/Os dados do processo não carregaram/);

    fireEvent.change(within(dialog).getByLabelText('Caminho'), {
      target: { value: 'approved' },
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Seguir pelo caminho' }),
    );

    await vi.waitFor(() => expect(onDecided).toHaveBeenCalled());
    expect(tasks.decisions[0]).toMatchObject({ exits: ['approved'] });
  });
});
