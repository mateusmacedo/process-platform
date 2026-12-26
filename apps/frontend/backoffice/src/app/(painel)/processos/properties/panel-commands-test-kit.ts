import { type Mocked, vi } from 'vitest';

import type { PanelCommands } from './panel-commands';

/** Os comandos do painel, cada um um `vi.fn()` que o teste confere. */
export type PanelCommandsMock = Mocked<PanelCommands>;

/** Todos os comandos do painel de propriedades como `vi.fn()`, para os testes conferirem o que o painel pediu. */
export function panelCommandsMock(): PanelCommandsMock {
  return {
    updateBlock: vi.fn(),
    addBranch: vi.fn(),
    renameBranch: vi.fn(),
    updateBranch: vi.fn(),
    setDefaultBranch: vi.fn(),
    removeBranch: vi.fn(),
    updateStepField: vi.fn(),
    openFormBuilder: vi.fn(),
    addMapping: vi.fn(),
    updateMapping: vi.fn(),
    removeMapping: vi.fn(),
    setActivityInput: vi.fn(),
    updateEdgeLabel: vi.fn(),
    linkData: vi.fn(),
    unlinkData: vi.fn(),
    updateEdgeAnchor: vi.fn(),
    duplicateSelected: vi.fn(),
    deleteSelected: vi.fn(),
    convert: vi.fn(),
    addException: vi.fn(),
    moveToLane: vi.fn(),
    openSubprocess: vi.fn(),
    requestInsertOnEdge: vi.fn(),
    focusIssue: vi.fn(),
    focusBlock: vi.fn(),
    createId: vi.fn(() => 'novo'),
    createDeclarationFor: vi.fn(),
  };
}
