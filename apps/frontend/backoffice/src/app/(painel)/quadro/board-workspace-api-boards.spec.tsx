import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';
import {
  renderWorkspace,
  SALES,
  workspaceTree,
} from './board-workspace-api-test-kit';
import { cardTitles } from './lane-screen-test-kit';
import { boardOnScreen, serviceWith } from './service-screen-test-kit';

describe('BoardWorkspace com a API ligada: quadros e endereço', () => {
  afterEach(() => localStorage.clear());

  it('ao voltar por um link que pede outro quadro, abre o quadro pedido', async () => {
    const service = serviceWith(SALES, { id: 'b-2', name: 'Compras' });
    window.history.replaceState(null, '', '/quadro');
    const { rerender } = render(workspaceTree({ service }));
    await boardOnScreen();

    act(() => rerender(workspaceTree({ service, visible: false })));
    window.history.replaceState(null, '', '/quadro?quadro=b-2');
    act(() => rerender(workspaceTree({ service })));

    expect(
      await screen.findByRole('option', { name: 'Compras', selected: true }),
    ).toBeTruthy();
    await boardOnScreen();
  });

  it('volta o quadro à lista, com o aviso, quando o serviço não o exclui', async () => {
    const service = serviceWith(SALES, { id: 'b-2', name: 'Zeladoria' });
    renderWorkspace({ service });
    await boardOnScreen();
    service.failNext({
      method: 'removeBoard',
      failure: {
        kind: 'server',
        status: 403,
        code: 'forbidden',
      },
    });

    fireEvent.click(screen.getByRole('button', { name: 'Excluir quadro' }));
    const dialog = await screen.findByRole('dialog', {
      name: /^Excluir o quadro/,
    });
    const removed = dialog.querySelector('.modal-title')?.textContent ?? '';
    const name = removed.replace('Excluir o quadro ', '');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Excluir' }));

    expect(
      await screen.findByText(
        `Não foi possível excluir o quadro ${name}. ${BOARD_ERROR_MESSAGES.forbidden}`,
      ),
    ).toBeTruthy();
    expect(screen.getByRole('option', { name })).toBeTruthy();
  });

  it('renomeia o quadro pela janela "Configurar quadro"', async () => {
    const service = serviceWith(SALES);
    renderWorkspace({ service });
    await boardOnScreen();

    fireEvent.click(screen.getByRole('button', { name: 'Configurar quadro' }));
    const dialog = await screen.findByRole('dialog', {
      name: 'Configurar quadro',
    });
    fireEvent.change(within(dialog).getByLabelText('Nome do quadro'), {
      target: { value: 'Vendas 2026' },
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Salvar' }));

    expect(
      await screen.findByRole('option', {
        name: 'Vendas 2026',
        selected: true,
      }),
    ).toBeTruthy();
    expect(service.calls.map((call) => call.method)).toContain('changeBoard');
  });

  it('abre o quadro sem receber as pessoas, com as do access do painel', async () => {
    render(workspaceTree({ service: serviceWith(SALES), withPeople: false }));
    await boardOnScreen();

    expect(cardTitles('A fazer')).toEqual(['Contrato', 'Proposta']);
  });

  it('ao voltar por um link que pede um quadro que não existe, fica no quadro aberto', async () => {
    const service = serviceWith(SALES);
    window.history.replaceState(null, '', '/quadro');
    const { rerender } = render(workspaceTree({ service }));
    await boardOnScreen();

    act(() => rerender(workspaceTree({ service, visible: false })));
    window.history.replaceState(null, '', '/quadro?quadro=sumiu');
    act(() => rerender(workspaceTree({ service })));

    await waitFor(() =>
      expect(new URL(window.location.href).searchParams.get('quadro')).toBe(
        'b-1',
      ),
    );
    expect(
      screen.getByRole('option', { name: 'Vendas', selected: true }),
    ).toBeTruthy();
  });
});
