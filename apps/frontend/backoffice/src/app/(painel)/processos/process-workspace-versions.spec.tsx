import { fireEvent, screen, within } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';

import { mockReactFlow } from './react-flow-test-setup';
import { button, PUBLISHED_NAME, renderWorkspace } from './workspace-test-kit';

mockReactFlow();

afterEach(() => {
  window.history.replaceState(null, '', '/');
});

async function openVersions() {
  fireEvent.click(button('Versões (1)'));
  const dialog = await screen.findByRole('dialog', {
    name: `Versões de ${PUBLISHED_NAME}`,
  });
  await within(dialog).findByText('Versão 1');
  return dialog;
}

describe('ProcessWorkspace: janela de versões', () => {
  it('desativa a versão depois de confirmar na própria linha', async () => {
    const { api } = await renderWorkspace({ lastActive: 'p-2' });
    const dialog = await openVersions();

    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Desativar a versão 1' }),
    );
    expect(within(dialog).getByText('Tirar de novos inícios?')).toBeTruthy();
    expect(api.versionsOf('p-2')[0]?.active).toBe(true);
    fireEvent.click(
      within(dialog).getByRole('button', {
        name: 'Confirmar a desativação da versão 1',
      }),
    );

    expect(await within(dialog).findByText('Desativada')).toBeTruthy();
    expect(api.versionsOf('p-2')[0]?.active).toBe(false);
    expect(
      within(dialog).queryByRole('button', { name: 'Desativar a versão 1' }),
    ).toBeNull();
  });

  it('desiste da desativação sem chamar o serviço', async () => {
    const { api } = await renderWorkspace({ lastActive: 'p-2' });
    const dialog = await openVersions();

    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Desativar a versão 1' }),
    );
    fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));

    expect(
      within(dialog).getByRole('button', { name: 'Desativar a versão 1' }),
    ).toBeTruthy();
    expect(api.calls).not.toContain('deactivateVersion:p-2');
  });

  it('mostra o motivo quando o serviço recusa a desativação, e a versão segue ativa', async () => {
    const { api } = await renderWorkspace({ lastActive: 'p-2' });
    api.failNext('deactivateVersion', failed({ kind: 'timeout' }));
    const dialog = await openVersions();

    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Desativar a versão 1' }),
    );
    fireEvent.click(
      within(dialog).getByRole('button', {
        name: 'Confirmar a desativação da versão 1',
      }),
    );

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'O servidor demorou demais para responder. Tente de novo.',
    );
    expect(within(dialog).queryByText('Desativada')).toBeNull();
  });

  it('compara a versão com o rascunho pelo serviço', async () => {
    const { api } = await renderWorkspace({ lastActive: 'p-2' });
    api.respondComparison(({ from, to }) => ({
      from,
      to,
      nodes: { added: ['task-1'], removed: [], changed: [] },
      edges: { added: [], removed: [], changed: [] },
    }));
    const dialog = await openVersions();

    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Comparar revisões' }),
    );
    fireEvent.click(within(dialog).getByRole('button', { name: 'Comparar' }));

    const blocks = await within(dialog).findByRole('region', {
      name: 'Blocos (1)',
    });
    expect(within(blocks).getByText('Acrescentado')).toBeTruthy();
    expect(api.calls).toContain('compareRevisions');
  });
});
