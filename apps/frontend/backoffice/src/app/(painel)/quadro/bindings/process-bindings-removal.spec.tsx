import { fireEvent, screen, within } from '@testing-library/react';

import { bindingRefusal } from '@/shared/api/binding-api-fake';
import { TEST_WORKSPACE_ID } from '@/shared/process/process-providers-test-kit';

import { inUse, renderField } from './process-bindings-test-kit';

const REMOVE = 'Remover o vínculo: Revisão de contrato, versão 1';

async function askRemoval(): Promise<void> {
  fireEvent.click(await screen.findByRole('button', { name: REMOVE }));
}

function confirmRemoval(): void {
  fireEvent.click(screen.getByRole('button', { name: 'Remover vínculo' }));
}

describe('ProcessBindingsField: remover um vínculo', () => {
  it('pede confirmação, remove o vínculo na versão lida e o tira da lista', async () => {
    const { bindings } = renderField({ bindings: [inUse({ version: 3 })] });

    await askRemoval();
    expect(screen.getByText(/Remover este vínculo\?/)).toBeTruthy();
    confirmRemoval();

    expect(
      await screen.findByText('Nenhum processo vinculado ao quadro.'),
    ).toBeTruthy();
    expect(screen.getByText(/^Vínculo removido\./)).toBeTruthy();
    expect(bindings.removals).toHaveLength(1);
    expect(bindings.removals[0]).toMatchObject({
      workspaceId: TEST_WORKSPACE_ID,
      boardId: 'b-1',
      bindingKey: 'revisao-de-contrato',
      revision: 3,
    });
    expect(bindings.bindings()).toEqual([]);
  });

  it('cancela a remoção sem chamar o serviço', async () => {
    const { bindings } = renderField({ bindings: [inUse()] });

    await askRemoval();
    fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));

    expect(screen.queryByText(/Remover este vínculo\?/)).toBeNull();
    expect(bindings.calls).not.toContain('removeBinding:revisao-de-contrato');
  });

  it('mostra a recusa do serviço, mantém o vínculo e tenta de novo com a mesma chave', async () => {
    const { bindings } = renderField({ bindings: [inUse()] });
    bindings.failNext(
      'removeBinding',
      bindingRefusal({ status: 503, code: 'internal' }),
    );

    await askRemoval();
    confirmRemoval();

    const alert = await screen.findByRole('alert');
    expect(
      within(alert).getByText(/O vínculo não foi removido\./),
    ).toBeTruthy();
    expect(screen.getByText('Vínculo na versão 1')).toBeTruthy();
    confirmRemoval();

    expect(
      await screen.findByText('Nenhum processo vinculado ao quadro.'),
    ).toBeTruthy();
    expect(bindings.removals[1]?.idempotencyKey).toBe(
      bindings.removals[0]?.idempotencyKey,
    );
  });

  it('não oferece remover enquanto um vínculo está em edição', async () => {
    renderField({ bindings: [inUse()] });

    fireEvent.click(
      await screen.findByRole('button', {
        name: 'Alterar o vínculo: Revisão de contrato, versão 1',
      }),
    );

    expect(screen.queryByRole('button', { name: REMOVE })).toBeNull();
  });

  it('vincula de novo o mesmo processo depois da remoção, na versão seguinte à inativa', async () => {
    const { bindings } = renderField({ bindings: [inUse({ version: 2 })] });
    await askRemoval();
    confirmRemoval();
    await screen.findByText('Nenhum processo vinculado ao quadro.');

    fireEvent.click(screen.getByRole('button', { name: 'Vincular processo' }));
    await screen.findByRole('combobox', {
      name: 'Marco Em análise: coluna de destino',
    });
    fireEvent.click(screen.getByRole('button', { name: 'Ativar vínculo' }));

    expect(
      await screen.findByText(/Vínculo ativado na versão 4\./),
    ).toBeTruthy();
    expect(bindings.activations[0]).toMatchObject({
      bindingKey: 'revisao-de-contrato',
      revision: 0,
    });
  });
});
