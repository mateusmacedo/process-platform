import { lacksWorkspace } from './no-workspace';
import type { Session, WorkspaceAccess } from './session';

const LEGAL: WorkspaceAccess = { id: 'w-1', name: 'Jurídico', permissions: [] };

function sessionOf(overrides: Partial<Session>): Session {
  return {
    status: 'ready',
    user: { displayName: 'Ana' },
    permissions: new Set(),
    reload: () => undefined,
    ...overrides,
  };
}

describe('lacksWorkspace', () => {
  it('vale para quem está logado sem nenhum workspace', () => {
    expect(lacksWorkspace(sessionOf({ workspaces: [] }))).toBe(true);
  });

  it('não vale para quem participa de um workspace', () => {
    expect(lacksWorkspace(sessionOf({ workspaces: [LEGAL] }))).toBe(false);
  });

  it('não vale para quem administra a plataforma', () => {
    const session = sessionOf({ workspaces: [], platformAdmin: true });

    expect(lacksWorkspace(session)).toBe(false);
  });

  it('não vale para a sessão que não conhece workspaces', () => {
    expect(lacksWorkspace(sessionOf({}))).toBe(false);
  });

  it('não vale enquanto a sessão não fica pronta', () => {
    const session = sessionOf({ status: 'loading', workspaces: [] });

    expect(lacksWorkspace(session)).toBe(false);
  });
});
