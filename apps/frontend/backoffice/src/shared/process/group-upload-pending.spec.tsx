import { fireEvent, render, screen, within } from '@testing-library/react';

import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeTask, fakeTaskApi } from '@/shared/api/task-api-fake';

import { TaskDecisionDialog } from './task-decision-dialog';

const TASK = fakeTask({
  taskId: 'run-1.a-1',
  stepName: 'Anexar',
  fields: [
    {
      id: 'g',
      label: 'Sócios',
      type: 'group',
      required: false,
      fields: [
        {
          id: 's1',
          label: 'Contrato',
          type: 'file',
          required: false,
          file: { types: ['pdf'], maxBytes: 1000 },
        },
      ],
    },
  ],
});

describe('decisão com arquivo de célula', () => {
  it('espera o envio terminar antes de concluir', async () => {
    const tasks = {
      ...fakeTaskApi([TASK]),
      uploadFile: vi.fn(() => new Promise<never>(() => {})),
    };
    render(
      <PanelApiProvider value={{ tasks } as unknown as PanelApi}>
        <TaskDecisionDialog
          task={TASK}
          workspaceId="w-1"
          onClose={vi.fn()}
          onDecided={vi.fn()}
        />
      </PanelApiProvider>,
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Decidir: Anexar',
    });

    fireEvent.change(
      within(dialog).getByLabelText('Sócios, linha 1, Contrato'),
      { target: { files: [new File(['abc'], 'a.pdf')] } },
    );

    expect(
      await within(dialog).findByText(
        'Aguarde o envio do arquivo terminar para concluir.',
      ),
    ).toBeDefined();
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Concluir etapa' }),
    );
    expect(tasks.decisions).toEqual([]);
  });
});
