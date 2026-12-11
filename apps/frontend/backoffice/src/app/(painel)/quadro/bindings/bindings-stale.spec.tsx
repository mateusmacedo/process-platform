import { fireEvent, screen, waitFor } from '@testing-library/react';

import { bindingRefusal } from '@/shared/api/binding-api-fake';
import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import { inUse, renderField } from './process-bindings-test-kit';

const STALE = bindingRefusal({ status: 412, code: 'precondition_failed' });

function listings(calls: readonly string[]): number {
  return calls.filter((call) => call === 'listBindings').length;
}

describe('ProcessBindingsField: vínculo que mudou em outro lugar', () => {
  it('depois do 412 na ativação, fecha a edição, avisa e relê os vínculos', async () => {
    const { bindings } = renderField({ bindings: [inUse({ version: 2 })] });
    bindings.failNext('activateBinding', STALE);

    fireEvent.click(
      await screen.findByRole('button', {
        name: 'Alterar o vínculo: Revisão de contrato, versão 1',
      }),
    );
    await screen.findByLabelText('Marco Em análise: coluna de destino');
    fireEvent.click(screen.getByRole('button', { name: 'Ativar vínculo' }));

    expect(
      await screen.findByText(BOARD_ERROR_MESSAGES.precondition_failed),
    ).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Ativar vínculo' })).toBeNull();
    await waitFor(() => expect(listings(bindings.calls)).toBe(2));
  });

  it('depois do 412 na remoção, fecha a confirmação, avisa e relê os vínculos', async () => {
    const { bindings } = renderField({ bindings: [inUse({ version: 3 })] });
    bindings.failNext('removeBinding', STALE);

    fireEvent.click(
      await screen.findByRole('button', {
        name: 'Remover o vínculo: Revisão de contrato, versão 1',
      }),
    );
    fireEvent.click(screen.getByRole('button', { name: 'Remover vínculo' }));

    expect(
      await screen.findByText(BOARD_ERROR_MESSAGES.precondition_failed),
    ).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Remover vínculo' }),
    ).toBeNull();
    await waitFor(() => expect(listings(bindings.calls)).toBe(2));
  });
});
