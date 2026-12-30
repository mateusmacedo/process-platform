import { act, renderHook, waitFor } from '@testing-library/react';
import type { Mock } from 'vitest';

import {
  TAB_OWNER_STORAGE_KEY,
  TAB_WORKSPACE_STORAGE_KEY,
} from '@/core/session/active-workspace';
import type {
  Session,
  SessionAccess,
  WorkspaceAccess,
} from '@/core/session/session';
import { createHttpClient } from '@/shared/api/http-client';
import {
  createSessionApi,
  type SessionApi,
  type SessionCheck,
} from '@/shared/api/session-api';

import { useBffSession } from './use-bff-session';

interface Harness {
  readonly api: SessionApi;
  readonly navigate: Mock<(url: string) => void>;
  readonly currentPath: () => string;
}

interface HarnessOptions {
  readonly check: SessionCheck;
  readonly path?: string;
}

function harness({ check, path = '/quadro' }: HarnessOptions): Harness {
  return {
    api: {
      current: vi.fn(async () => check),
      end: vi.fn(async () => undefined),
    },
    navigate: vi.fn<(url: string) => void>(),
    currentPath: () => path,
  };
}

const LEGAL: WorkspaceAccess = {
  id: 'w-1',
  name: 'Jurídico',
  permissions: ['boards:read'],
};
const SALES: WorkspaceAccess = {
  id: 'w-2',
  name: 'Vendas',
  permissions: ['boards:read', 'tasks:read'],
};

const SIGNED_IN = {
  kind: 'signed-in',
  user: { displayName: 'Ana' },
  access: { platformAdmin: false, workspaces: [LEGAL] },
} satisfies SessionCheck;

function signedInWith(access: SessionAccess): SessionCheck {
  return { ...SIGNED_IN, access };
}

const WITH_TWO_WORKSPACES = {
  ...SIGNED_IN,
  user: { displayName: 'Ana', personId: 'p-ana' },
  access: { platformAdmin: false, workspaces: [LEGAL, SALES] },
} satisfies SessionCheck;

const WITHOUT_PERSON_ID = {
  ...WITH_TWO_WORKSPACES,
  user: { displayName: 'Ana' },
} satisfies SessionCheck;

interface TabSeed {
  readonly workspaceId: string;
  readonly personId: string;
}

function seedTab({ workspaceId, personId }: TabSeed): void {
  window.sessionStorage.setItem(TAB_WORKSPACE_STORAGE_KEY, workspaceId);
  window.sessionStorage.setItem(TAB_OWNER_STORAGE_KEY, personId);
}

function tabContent(): (string | null)[] {
  return [
    window.sessionStorage.getItem(TAB_WORKSPACE_STORAGE_KEY),
    window.sessionStorage.getItem(TAB_OWNER_STORAGE_KEY),
  ];
}

/** Uma resposta do BFF a `GET /auth/session`; `NETWORK_FAILURE` é a requisição que nem chega a ele. */
interface BffReply {
  readonly status: number;
  readonly body?: unknown;
}

const NETWORK_FAILURE = 'network-failure';

type BffAnswer = BffReply | typeof NETWORK_FAILURE;

const ANA_IN_LEGAL: BffReply = {
  status: 200,
  body: { user: { displayName: 'Ana' }, workspaces: [LEGAL] },
};

/** A API de sessão de verdade, sobre um BFF simulado que responde as leituras na ordem dada. */
function bffAnswering(answers: readonly BffAnswer[]): SessionApi {
  const pending = [...answers];
  const send = vi.fn(async () => {
    const answer = pending.shift();
    if (answer === undefined || answer === NETWORK_FAILURE) {
      throw new TypeError('Failed to fetch');
    }
    return new Response(JSON.stringify(answer.body ?? null), {
      status: answer.status,
    });
  });
  return createSessionApi(createHttpClient({ baseUrl: '', fetch: send }));
}

interface RecheckParams {
  readonly answers: readonly BffAnswer[];
  readonly path?: string;
}

interface RecheckOutcome {
  readonly options: Harness;
  readonly result: { readonly current: Session };
}

/**
 * Monta a sessão com a primeira resposta, espera ficar pronta e relê em silêncio com a segunda, esperando a leitura
 * terminar: sem isso, o teste de que nada mudou passaria antes de a releitura acontecer.
 */
async function recheckAfterReady({
  answers,
  path,
}: RecheckParams): Promise<RecheckOutcome> {
  const api = bffAnswering(answers);
  const current = vi.fn(api.current);
  const options: Harness = {
    ...harness({ check: SIGNED_IN, path }),
    api: { ...api, current },
  };
  const rendered = renderHook(() => useBffSession(options));
  await waitFor(() => expect(rendered.result.current.status).toBe('ready'));

  await act(async () => {
    rendered.result.current.recheck?.();
    await current.mock.results.at(-1)?.value;
  });

  expect(current).toHaveBeenCalledTimes(2);
  return { options, result: rendered.result };
}

interface TabUse {
  readonly personId: string;
  readonly workspaces: readonly WorkspaceAccess[];
  readonly path?: string;
}

function checkOf({ personId, workspaces }: TabUse): SessionCheck {
  return {
    kind: 'signed-in',
    user: { displayName: personId, personId },
    access: { platformAdmin: false, workspaces },
  };
}

/** Monta a sessão de uma pessoa nesta aba, como a produção monta, e devolve o resultado dela. */
async function openTabAs(use: TabUse) {
  const options = harness({ check: checkOf(use), path: use.path });
  const rendered = renderHook(() => useBffSession(options));
  await waitFor(() => expect(rendered.result.current.status).toBe('ready'));
  return rendered;
}

/** Ana usa Vendas nesta aba e a página é descarregada, sem passar por "Sair", como na sessão que expira. */
async function anaLeftTheTabInSales(): Promise<void> {
  const tab = await openTabAs({
    personId: 'p-ana',
    workspaces: [LEGAL, SALES],
    path: '/quadro?espaco=w-2',
  });
  expect(tab.result.current.activeWorkspace).toEqual(SALES);
  tab.unmount();
}

describe('useBffSession', () => {
  beforeEach(() => {
    window.localStorage.clear();
    window.sessionStorage.clear();
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('começa carregando e fica pronta com quem está logado', async () => {
    const options = harness({ check: SIGNED_IN });

    const { result } = renderHook(() => useBffSession(options));

    expect(result.current.status).toBe('loading');
    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.user).toEqual({ displayName: 'Ana' });
    expect(result.current.platformAdmin).toBe(false);
    expect(result.current.workspaces).toEqual([LEGAL]);
    expect(options.navigate).not.toHaveBeenCalled();
  });

  it('sem escolha guardada, usa o primeiro workspace e só as permissões dele', async () => {
    const options = harness({ check: WITH_TWO_WORKSPACES });

    const { result } = renderHook(() => useBffSession(options));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.activeWorkspace).toEqual(LEGAL);
    expect([...result.current.permissions]).toEqual(['boards:read']);
  });

  it('usa o workspace que a aba usava', async () => {
    seedTab({ workspaceId: 'w-2', personId: 'p-ana' });
    const options = harness({ check: WITH_TWO_WORKSPACES });

    const { result } = renderHook(() => useBffSession(options));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.activeWorkspace).toEqual(SALES);
    expect([...result.current.permissions].sort()).toEqual([
      'boards:read',
      'tasks:read',
    ]);
    expect(result.current.lostWorkspaceId).toBeUndefined();
  });

  it('o espaço pedido pelo endereço vale mais que o da aba e passa a ser o dela', async () => {
    seedTab({ workspaceId: 'w-1', personId: 'p-ana' });
    const options = harness({
      check: WITH_TWO_WORKSPACES,
      path: '/quadro?espaco=w-2',
    });

    const { result } = renderHook(() => useBffSession(options));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.activeWorkspace).toEqual(SALES);
    expect(tabContent()).toEqual(['w-2', 'p-ana']);
  });

  it('não lê o espaço que o navegador guardava para todas as abas', async () => {
    window.localStorage.setItem(TAB_WORKSPACE_STORAGE_KEY, 'w-2');
    window.localStorage.setItem(TAB_OWNER_STORAGE_KEY, 'p-ana');
    const options = harness({ check: WITH_TWO_WORKSPACES });

    const { result } = renderHook(() => useBffSession(options));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.activeWorkspace).toEqual(LEGAL);
  });

  it('quando o da aba saiu da lista, abre outro e diz qual se perdeu', async () => {
    seedTab({ workspaceId: 'w-removido', personId: 'p-ana' });
    const options = harness({
      check: WITH_TWO_WORKSPACES,
      path: '/quadro?espaco=w-removido',
    });

    const { result } = renderHook(() => useBffSession(options));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.activeWorkspace).toEqual(LEGAL);
    expect(result.current.lostWorkspaceId).toBe('w-removido');
    expect(window.sessionStorage.getItem(TAB_WORKSPACE_STORAGE_KEY)).toBe(
      'w-1',
    );
  });

  it('escolher um workspace troca as permissões e guarda a escolha na aba', async () => {
    const options = harness({ check: WITH_TWO_WORKSPACES });
    const { result } = renderHook(() => useBffSession(options));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    act(() => result.current.selectWorkspace?.('w-2'));

    expect(result.current.activeWorkspace).toEqual(SALES);
    expect(result.current.permissions.has('tasks:read')).toBe(true);
    expect(window.sessionStorage.getItem(TAB_WORKSPACE_STORAGE_KEY)).toBe(
      'w-2',
    );
    expect(window.sessionStorage.getItem(TAB_OWNER_STORAGE_KEY)).toBe('p-ana');
    expect(window.localStorage.getItem(TAB_WORKSPACE_STORAGE_KEY)).toBeNull();
  });

  it('um endereço alheio deixa a sessão sem espaço, sem permissões e sem gravar na aba', async () => {
    seedTab({ workspaceId: 'w-1', personId: 'p-ana' });
    const options = harness({
      check: WITH_TWO_WORKSPACES,
      path: '/quadro?espaco=w-alheio',
    });

    const { result } = renderHook(() => useBffSession(options));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.refusedWorkspaceId).toBe('w-alheio');
    expect(result.current.activeWorkspace).toBeUndefined();
    expect(result.current.permissions.size).toBe(0);
    expect(result.current.lostWorkspaceId).toBeUndefined();
    expect(window.sessionStorage.getItem(TAB_WORKSPACE_STORAGE_KEY)).toBe(
      'w-1',
    );
  });

  it('escolher um espaço alheio recusa, e escolher um alcançável encerra a recusa', async () => {
    const options = harness({ check: WITH_TWO_WORKSPACES });
    const { result } = renderHook(() => useBffSession(options));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    act(() => result.current.selectWorkspace?.('w-alheio'));

    expect(result.current.refusedWorkspaceId).toBe('w-alheio');
    expect(result.current.activeWorkspace).toBeUndefined();
    expect(window.sessionStorage.getItem(TAB_WORKSPACE_STORAGE_KEY)).toBe(
      'w-1',
    );

    act(() => result.current.selectWorkspace?.('w-2'));

    expect(result.current.refusedWorkspaceId).toBeUndefined();
    expect(result.current.activeWorkspace).toEqual(SALES);
    expect(window.sessionStorage.getItem(TAB_WORKSPACE_STORAGE_KEY)).toBe(
      'w-2',
    );
  });

  it('com o armazenamento bloqueado, usa o primeiro workspace e a troca vale até recarregar', async () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('bloqueado');
    });
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('bloqueado');
    });
    const options = harness({ check: WITH_TWO_WORKSPACES });
    const { result } = renderHook(() => useBffSession(options));
    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.activeWorkspace).toEqual(LEGAL);

    act(() => result.current.selectWorkspace?.('w-2'));

    expect(result.current.activeWorkspace).toEqual(SALES);
  });

  it('sem nenhum workspace, fica pronta sem workspace ativo e sem permissões', async () => {
    const options = harness({
      check: signedInWith({ platformAdmin: false, workspaces: [] }),
    });

    const { result } = renderHook(() => useBffSession(options));

    await waitFor(() => expect(result.current.status).toBe('ready'));
    expect(result.current.workspaces).toEqual([]);
    expect(result.current.activeWorkspace).toBeUndefined();
    expect(result.current.permissions.size).toBe(0);
    expect(options.navigate).not.toHaveBeenCalled();
  });

  it('repassa quem administra a plataforma', async () => {
    const options = harness({
      check: signedInWith({ platformAdmin: true, workspaces: [] }),
    });

    const { result } = renderHook(() => useBffSession(options));

    await waitFor(() => expect(result.current.platformAdmin).toBe(true));
  });

  it('sem sessão, manda para a página de entrar com o caminho de volta e segue carregando', async () => {
    const options = harness({
      check: { kind: 'signed-out' },
      path: '/processos/tarefas?x=1',
    });

    const { result } = renderHook(() => useBffSession(options));

    await waitFor(() =>
      expect(options.navigate).toHaveBeenCalledWith(
        '/entrar?returnTo=%2Fprocessos%2Ftarefas%3Fx%3D1',
      ),
    );
    expect(result.current.status).toBe('loading');
  });

  it.each(['/entrar', '/entrar?returnTo=%2Fquadro'])(
    'em %s, sem sessão, não navega e a sessão fica expirada',
    async (path) => {
      const options = harness({ check: { kind: 'signed-out' }, path });

      const { result } = renderHook(() => useBffSession(options));

      await waitFor(() => expect(result.current.status).toBe('expired'));
      expect(options.navigate).not.toHaveBeenCalled();
    },
  );

  it('com o BFF fora do ar, mostra um erro seguro e não manda para o login', async () => {
    const options = harness({ check: { kind: 'unavailable' } });

    const { result } = renderHook(() => useBffSession(options));

    await waitFor(() => expect(result.current.status).toBe('error'));
    expect(result.current.error).toBe(
      'Não foi possível verificar sua sessão agora.',
    );
    expect(options.navigate).not.toHaveBeenCalled();
  });

  it('não muda o estado depois de desmontar', async () => {
    const options = harness({ check: { kind: 'signed-out' } });

    const { unmount } = renderHook(() => useBffSession(options));
    unmount();
    await act(async () => undefined);

    expect(options.navigate).not.toHaveBeenCalled();
  });

  it('entrar leva à página de entrar com o caminho atual', async () => {
    const options = harness({ check: SIGNED_IN, path: '/quadro' });
    const { result } = renderHook(() => useBffSession(options));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    act(() => result.current.signIn?.());

    expect(options.navigate).toHaveBeenCalledWith('/entrar?returnTo=%2Fquadro');
  });

  it('entrar, na própria página de entrar, não manda a página como destino', async () => {
    const options = harness({
      check: { kind: 'signed-out' },
      path: '/entrar?returnTo=%2Fquadro',
    });
    const { result } = renderHook(() => useBffSession(options));
    await waitFor(() => expect(result.current.status).toBe('expired'));

    act(() => result.current.signIn?.());

    expect(options.navigate).toHaveBeenCalledWith('/entrar');
  });

  it.each(['/entrar/nova-senha?returnTo=%2Fquadro', '/entrar/recuperar-senha'])(
    'sem sessão, deixa a pessoa em %s',
    async (path) => {
      const options = harness({ check: { kind: 'signed-out' }, path });

      const { result } = renderHook(() => useBffSession(options));

      await waitFor(() => expect(result.current.status).toBe('expired'));
      expect(options.navigate).not.toHaveBeenCalled();
    },
  );

  it('sem sessão, uma rota que só começa como a de entrar não conta', async () => {
    const options = harness({
      check: { kind: 'signed-out' },
      path: '/entrarx',
    });

    renderHook(() => useBffSession(options));

    await waitFor(() =>
      expect(options.navigate).toHaveBeenCalledWith(
        '/entrar?returnTo=%2Fentrarx',
      ),
    );
  });

  it('recarregar navega para o endereço atual', async () => {
    const options = harness({ check: SIGNED_IN, path: '/quadro?card=1' });
    const { result } = renderHook(() => useBffSession(options));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    act(() => result.current.reload());

    expect(options.navigate).toHaveBeenCalledWith('/quadro?card=1');
  });

  it.each<[string, BffAnswer]>([
    ['o BFF responde 500', { status: 500, body: { error: {} } }],
    ['a borda responde 502', { status: 502, body: { error: {} } }],
    ['a rede falha', NETWORK_FAILURE],
  ])(
    'releitura silenciosa: quando %s, mantém a sessão da tela, sem navegar',
    async (_, answer) => {
      const { options, result } = await recheckAfterReady({
        answers: [ANA_IN_LEGAL, answer],
      });

      expect(result.current.status).toBe('ready');
      expect(result.current.error).toBeUndefined();
      expect(result.current.user).toEqual({ displayName: 'Ana' });
      expect(result.current.workspaces).toEqual([LEGAL]);
      expect(options.navigate).not.toHaveBeenCalled();
    },
  );

  it('releitura silenciosa: sem sessão (401), manda para a página de entrar com o caminho de volta', async () => {
    const { options } = await recheckAfterReady({
      answers: [ANA_IN_LEGAL, { status: 401, body: { error: {} } }],
      path: '/quadro?card=1',
    });

    expect(options.navigate).toHaveBeenCalledWith(
      '/entrar?returnTo=%2Fquadro%3Fcard%3D1',
    );
  });

  it('releitura silenciosa: sem sessão (401) na própria página de entrar, a sessão fica expirada', async () => {
    const { options, result } = await recheckAfterReady({
      answers: [ANA_IN_LEGAL, { status: 401, body: { error: {} } }],
      path: '/entrar',
    });

    expect(result.current.status).toBe('expired');
    expect(options.navigate).not.toHaveBeenCalled();
  });

  it('releitura silenciosa: logada, troca as permissões pelas relidas', async () => {
    const { result } = await recheckAfterReady({
      answers: [
        ANA_IN_LEGAL,
        {
          status: 200,
          body: { user: { displayName: 'Ana' }, workspaces: [LEGAL, SALES] },
        },
      ],
    });

    expect(result.current.status).toBe('ready');
    expect(result.current.workspaces).toEqual([LEGAL, SALES]);
  });

  it('sair encerra a sessão no BFF e navega para a página de entrar', async () => {
    const options = harness({ check: SIGNED_IN });
    const { result } = renderHook(() => useBffSession(options));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    act(() => result.current.signOut?.());

    await waitFor(() =>
      expect(options.navigate).toHaveBeenCalledWith('/entrar'),
    );
    expect(options.api.end).toHaveBeenCalledOnce();
  });

  it('sair, sem resposta do BFF, volta para a página de entrar', async () => {
    const unreachable = createSessionApi(
      createHttpClient({
        baseUrl: '',
        fetch: vi.fn(async () => {
          throw new TypeError('Failed to fetch');
        }),
      }),
    );
    const signedIn = harness({ check: SIGNED_IN });
    const options = {
      ...signedIn,
      api: { current: signedIn.api.current, end: unreachable.end },
    };
    const { result } = renderHook(() => useBffSession(options));
    await waitFor(() => expect(result.current.status).toBe('ready'));

    act(() => result.current.signOut?.());

    await waitFor(() =>
      expect(options.navigate).toHaveBeenCalledWith('/entrar'),
    );
  });
});

describe('useBffSession, o espaço da aba é de quem o usou', () => {
  beforeEach(() => {
    window.localStorage.clear();
    window.sessionStorage.clear();
  });

  it('outra pessoa, sem acesso a ele, abre o primeiro dela e não recebe aviso de perda', async () => {
    await anaLeftTheTabInSales();

    const { result } = await openTabAs({
      personId: 'p-bia',
      workspaces: [LEGAL],
    });

    expect(result.current.activeWorkspace).toEqual(LEGAL);
    expect(result.current.lostWorkspaceId).toBeUndefined();
  });

  it('outra pessoa, com acesso a ele, não o herda', async () => {
    await anaLeftTheTabInSales();

    const { result } = await openTabAs({
      personId: 'p-bia',
      workspaces: [LEGAL, SALES],
    });

    expect(result.current.activeWorkspace).toEqual(LEGAL);
  });

  it('outra pessoa que chega pelo endereço de um espaço que não alcança vê a recusa', async () => {
    await anaLeftTheTabInSales();

    const { result } = await openTabAs({
      personId: 'p-bia',
      workspaces: [LEGAL],
      path: '/quadro?espaco=w-2',
    });

    expect(result.current.refusedWorkspaceId).toBe('w-2');
    expect(result.current.activeWorkspace).toBeUndefined();
    expect(result.current.lostWorkspaceId).toBeUndefined();
  });

  it('a mesma pessoa que volta continua no espaço da aba', async () => {
    await anaLeftTheTabInSales();

    const { result } = await openTabAs({
      personId: 'p-ana',
      workspaces: [LEGAL, SALES],
    });

    expect(result.current.activeWorkspace).toEqual(SALES);
  });
});

describe('useBffSession, sessão sem o id da pessoa', () => {
  beforeEach(() => {
    window.localStorage.clear();
    window.sessionStorage.clear();
  });

  async function open(path?: string) {
    const options = harness({ check: WITHOUT_PERSON_ID, path });
    const rendered = renderHook(() => useBffSession(options));
    await waitFor(() => expect(rendered.result.current.status).toBe('ready'));
    return rendered;
  }

  it('não usa o espaço guardado sem dono nem o grava de volta', async () => {
    window.sessionStorage.setItem(TAB_WORKSPACE_STORAGE_KEY, 'w-2');

    const { result } = await open();

    expect(result.current.activeWorkspace).toEqual(LEGAL);
    expect(result.current.lostWorkspaceId).toBeUndefined();
    expect(tabContent()).toEqual(['w-2', null]);
  });

  it('não usa o espaço guardado por uma pessoa e deixa o par dela como estava', async () => {
    seedTab({ workspaceId: 'w-2', personId: 'p-bia' });

    const { result } = await open();

    expect(result.current.activeWorkspace).toEqual(LEGAL);
    expect(tabContent()).toEqual(['w-2', 'p-bia']);
  });

  it('escolher um espaço vale na página e não grava nada', async () => {
    const { result } = await open();

    act(() => result.current.selectWorkspace?.('w-2'));

    expect(result.current.activeWorkspace).toEqual(SALES);
    expect(tabContent()).toEqual([null, null]);
  });

  it('o espaço pedido pelo endereço continua valendo, sem gravar', async () => {
    const { result } = await open('/quadro?espaco=w-2');

    expect(result.current.activeWorkspace).toEqual(SALES);
    expect(tabContent()).toEqual([null, null]);
  });
});
