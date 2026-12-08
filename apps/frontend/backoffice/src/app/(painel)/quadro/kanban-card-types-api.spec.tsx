import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import {
  boardOnScreen,
  openServiceCard,
  renderServiceWorkspace,
  serviceWith,
} from './service-screen-test-kit';
import type { BoardSeed } from './store/board-service-test-kit';

const TYPED: BoardSeed = {
  id: 'b-1',
  name: 'Vendas',
  cardTypes: [
    {
      id: 't-1',
      name: 'Pedido',
      fields: {
        type: 'object',
        properties: { nota: { type: 'string', title: 'Nota fiscal' } },
        required: [],
      },
    },
  ],
  columns: [
    {
      id: 'c-1',
      name: 'A fazer',
      cards: [{ id: 'x', title: 'Notebooks', typeId: 't-1' }],
    },
  ],
};

async function openTypeFields(): Promise<HTMLElement> {
  fireEvent.click(screen.getByRole('button', { name: /^Tipos/ }));
  fireEvent.click(screen.getByRole('button', { name: 'Gerenciar tipos' }));
  const dialog = await screen.findByRole('dialog', {
    name: 'Tipos de card do quadro',
  });
  fireEvent.click(
    within(dialog).getByRole('button', { name: 'Campos do tipo Pedido (1)' }),
  );
  await within(dialog).findByRole('group', { name: 'Campos de Pedido' });
  return dialog;
}

interface NewFieldParams {
  readonly dialog: HTMLElement;
  readonly title: string;
  readonly format: string;
}

function addField({ dialog, title, format }: NewFieldParams): void {
  const form = within(within(dialog).getByRole('form', { name: 'Novo campo' }));
  fireEvent.change(form.getByLabelText('Rótulo'), {
    target: { value: title },
  });
  fireEvent.change(form.getByLabelText('Formato'), {
    target: { value: format },
  });
  fireEvent.click(form.getByRole('button', { name: 'Adicionar campo' }));
}

describe('campos do tipo de card com a API ligada', () => {
  it('define os campos do tipo pela janela de tipos, e o card passa a mostrá-los', async () => {
    const service = serviceWith(TYPED);
    renderServiceWorkspace({ service });
    await boardOnScreen();

    const dialog = await openTypeFields();
    addField({ dialog, title: 'Prazo de entrega', format: 'date' });

    await waitFor(() => {
      expect(
        service.calls.filter((call) => call.method === 'defineCardTypeFields'),
      ).toHaveLength(1);
      expect(
        within(dialog).getByRole('group', { name: 'Campos de Pedido' })
          .textContent,
      ).toContain('Prazo de entrega (Data)');
    });

    fireEvent.click(within(dialog).getByRole('button', { name: 'Fechar' }));
    await waitFor(() =>
      expect(
        screen.queryByRole('dialog', { name: 'Tipos de card do quadro' }),
      ).toBeNull(),
    );
    const details = await openServiceCard('Notebooks');

    expect(within(details).getByLabelText('Nota fiscal')).toBeTruthy();
    expect(within(details).getByLabelText('Prazo de entrega')).toBeTruthy();
  });

  it('marca a parte que o serviço recusou, com o motivo dele', async () => {
    const service = serviceWith(TYPED);
    renderServiceWorkspace({ service });
    await boardOnScreen();

    const dialog = await openTypeFields();
    addField({ dialog, title: 'R'.repeat(81), format: 'text' });

    expect((await within(dialog).findByRole('alert')).textContent).toContain(
      'O quadro recusou os dados enviados. Confira e tente de novo.',
    );
    expect(
      within(dialog).getByText(
        'O campo precisa de title, o rótulo da tela, com até 80 caracteres.',
      ),
    ).toBeTruthy();
    expect(
      within(dialog).getByRole('group', { name: 'Campos de Pedido' })
        .textContent,
    ).not.toContain('RRRR');
  });

  it('mostra a recusa do serviço pelo texto do code, sem mudar os campos', async () => {
    const service = serviceWith(TYPED);
    service.failNext({
      method: 'defineCardTypeFields',
      failure: {
        kind: 'invalid',
        status: 403,
        code: 'forbidden',
      },
    });
    renderServiceWorkspace({ service });
    await boardOnScreen();

    const dialog = await openTypeFields();
    fireEvent.click(
      within(dialog).getByRole('button', {
        name: 'Remover o campo Nota fiscal',
      }),
    );

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Você não tem permissão para fazer isso neste espaço.',
    );
    expect(
      within(dialog).getByRole('button', {
        name: 'Remover o campo Nota fiscal',
      }),
    ).toBeTruthy();
  });
});
