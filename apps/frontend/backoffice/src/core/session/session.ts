export type SessionStatus = 'loading' | 'ready' | 'error' | 'expired';

export interface SessionUser {
  readonly displayName: string;
  readonly organization?: string;
  /** ID interno da pessoa no `access`, o mesmo que o quadro grava como autor. */
  readonly personId?: string;
}

/** As permissões de uma pessoa num workspace, como a API de autorização informa. */
export interface WorkspaceAccess {
  readonly id: string;
  readonly name: string;
  readonly permissions: readonly string[];
}

/** O que a API de autorização diz sobre quem está logado. */
export interface SessionAccess {
  readonly platformAdmin: boolean;
  readonly workspaces: readonly WorkspaceAccess[];
}

/**
 * Contrato que o shell espera da sessão: o menu lateral filtra pelas `permissions`, o cabeçalho mostra o `user` e o
 * layout troca a página pelo estado da sessão enquanto ela não fica pronta.
 */
export interface Session {
  readonly status: SessionStatus;
  readonly user: SessionUser | null;
  /** Permissões que liberam áreas do painel, como `quotes:read`. */
  readonly permissions: ReadonlySet<string>;
  /** Quem administra a plataforma vê o menu inteiro. Sem `platformAdmin`, vale `false`. */
  readonly platformAdmin?: boolean;
  /** Sem `workspaces`, a sessão não conhece workspaces e o menu do usuário não mostra o espaço. */
  readonly workspaces?: readonly WorkspaceAccess[];
  /** O workspace em uso; as `permissions` são as dele. */
  readonly activeWorkspace?: WorkspaceAccess;
  /** Com um id fora da lista, a sessão fica sem espaço até a escolha de um da lista. */
  readonly selectWorkspace?: (workspaceId: string) => void;
  /** O espaço que o endereço pede e a pessoa não alcança; enquanto vale, não há `activeWorkspace`. */
  readonly refusedWorkspaceId?: string;
  /** O espaço que a pessoa usava e deixou de alcançar; a tela avisa que abriu outro. */
  readonly lostWorkspaceId?: string;
  /** Os últimos espaços usados, do mais novo para o mais antigo, para abrirem a lista de troca. */
  readonly recentWorkspaceIds?: readonly string[];
  /** Marca o espaço como o último da conta, sem gravar; sem ele, a sessão não acompanha o último espaço. */
  readonly noteRecentWorkspace?: (workspaceId: string) => void;
  /** Texto seguro para mostrar ao usuário: nunca a mensagem crua de uma exceção, nem detalhe interno do servidor. */
  readonly error?: string;
  readonly reload: () => void;
  /** Relê a sessão sem recarregar a página; a falha passageira (rede ou `5xx`) mantém a sessão que a tela tem. */
  readonly recheck?: () => void;
  /** Sem `signIn`, a sessão expirada oferece só recarregar. */
  readonly signIn?: () => void;
  /** Sem `signOut`, o menu do usuário não mostra "Sair". */
  readonly signOut?: () => void;
}
