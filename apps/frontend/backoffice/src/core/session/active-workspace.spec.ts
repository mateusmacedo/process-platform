import { resolveActiveWorkspace } from './active-workspace';
import type { WorkspaceAccess } from './session';

const LEGAL: WorkspaceAccess = { id: 'w-1', name: 'Jurídico', permissions: [] };
const SALES: WorkspaceAccess = { id: 'w-2', name: 'Vendas', permissions: [] };
const PEOPLE: WorkspaceAccess = { id: 'w-3', name: 'Pessoas', permissions: [] };

const ALL = [LEGAL, SALES, PEOPLE];

describe('resolveActiveWorkspace', () => {
  it('usa o espaço do endereço antes do da aba e do da conta', () => {
    const resolved = resolveActiveWorkspace({
      workspaces: ALL,
      addressId: 'w-3',
      tabId: 'w-2',
      accountIds: ['w-1'],
    });

    expect(resolved).toEqual({ workspace: PEOPLE });
  });

  it('sem pedido no endereço, usa o espaço da aba antes do da conta', () => {
    const resolved = resolveActiveWorkspace({
      workspaces: ALL,
      addressId: null,
      tabId: 'w-2',
      accountIds: ['w-3'],
    });

    expect(resolved).toEqual({ workspace: SALES });
  });

  it('em uma aba nova, usa o último da conta que a pessoa ainda alcança', () => {
    const resolved = resolveActiveWorkspace({
      workspaces: ALL,
      addressId: null,
      tabId: null,
      accountIds: ['w-removido', 'w-3', 'w-2'],
    });

    expect(resolved).toEqual({ workspace: PEOPLE });
  });

  it('sem endereço, aba nem conta, usa o primeiro da lista', () => {
    const resolved = resolveActiveWorkspace({
      workspaces: ALL,
      addressId: null,
      tabId: null,
    });

    expect(resolved).toEqual({ workspace: LEGAL });
  });

  it('recusa o endereço que a pessoa não alcança, sem escolher outro espaço', () => {
    const resolved = resolveActiveWorkspace({
      workspaces: ALL,
      addressId: 'w-alheio',
      tabId: 'w-2',
    });

    expect(resolved).toEqual({ refusedId: 'w-alheio' });
  });

  it('recusa o endereço alheio também em uma aba nova', () => {
    const resolved = resolveActiveWorkspace({
      workspaces: ALL,
      addressId: 'w-alheio',
      tabId: null,
      accountIds: ['w-2'],
    });

    expect(resolved).toEqual({ refusedId: 'w-alheio' });
  });

  it('sem espaços, um endereço diferente do da aba não é recusa', () => {
    const resolved = resolveActiveWorkspace({
      workspaces: [],
      addressId: 'w-alheio',
      tabId: 'w-1',
    });

    expect(resolved.refusedId).toBeUndefined();
    expect(resolved.workspace).toBeUndefined();
  });

  it('quando o da aba saiu da lista, abre o da conta e diz qual se perdeu', () => {
    const resolved = resolveActiveWorkspace({
      workspaces: ALL,
      addressId: null,
      tabId: 'w-removido',
      accountIds: ['w-2'],
    });

    expect(resolved).toEqual({ workspace: SALES, lostId: 'w-removido' });
  });

  it('quando o da aba saiu da lista e a conta não tem outro, abre o primeiro', () => {
    const resolved = resolveActiveWorkspace({
      workspaces: ALL,
      addressId: 'w-removido',
      tabId: 'w-removido',
    });

    expect(resolved).toEqual({ workspace: LEGAL, lostId: 'w-removido' });
  });

  it('sem espaços, não devolve nenhum nem marca perda', () => {
    const resolved = resolveActiveWorkspace({
      workspaces: [],
      addressId: 'w-1',
      tabId: 'w-1',
      accountIds: ['w-1'],
    });

    expect(resolved.workspace).toBeUndefined();
    expect(resolved.lostId).toBeUndefined();
  });
});
