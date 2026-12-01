import { activeWorkspaceOf } from './active-workspace';
import type { WorkspaceAccess } from './session';

const LEGAL: WorkspaceAccess = { id: 'w-1', name: 'Jurídico', permissions: [] };
const SALES: WorkspaceAccess = { id: 'w-2', name: 'Vendas', permissions: [] };

describe('activeWorkspaceOf', () => {
  it('devolve o workspace escolhido quando a pessoa participa dele', () => {
    const active = activeWorkspaceOf({
      workspaces: [LEGAL, SALES],
      preferredId: 'w-2',
    });

    expect(active).toBe(SALES);
  });

  it('sem escolha, devolve o primeiro da lista', () => {
    const active = activeWorkspaceOf({
      workspaces: [LEGAL, SALES],
      preferredId: null,
    });

    expect(active).toBe(LEGAL);
  });

  it('com uma escolha que não está mais na lista, devolve o primeiro', () => {
    const active = activeWorkspaceOf({
      workspaces: [LEGAL, SALES],
      preferredId: 'w-removido',
    });

    expect(active).toBe(LEGAL);
  });

  it('sem workspaces, não devolve nenhum', () => {
    const active = activeWorkspaceOf({ workspaces: [], preferredId: 'w-1' });

    expect(active).toBeUndefined();
  });
});
