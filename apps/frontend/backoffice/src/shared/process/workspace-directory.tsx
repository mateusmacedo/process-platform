import {
  createContext,
  type ReactNode,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';

import { accessErrorMessage, createAccessApi } from '@/shared/api/access-api';
import { displayNameOf } from '@/shared/api/access-contract';
import type { ApiResult } from '@/shared/api/api-result';

/** Um papel ou uma pessoa que o responsável pode apontar: o id que o documento grava e o nome da tela. */
export interface DirectoryEntry {
  readonly id: string;
  readonly name: string;
}

/** Os papéis e as pessoas que participam do workspace ativo, em ordem de nome, e os papéis de cada pessoa. */
export interface WorkspaceDirectory {
  readonly roles: readonly DirectoryEntry[];
  readonly people: readonly DirectoryEntry[];
  /** Os ids dos papéis de cada membro, pelo id da pessoa; vazio quando a leitura não trouxe os papéis. */
  readonly rolesByPerson: ReadonlyMap<string, readonly string[]>;
}

/** A lista como o campo a vê: fora do editor de um workspace, em leitura, a falha com a nova tentativa, ou pronta. */
export type DirectoryReading =
  | { readonly kind: 'unavailable' }
  | { readonly kind: 'loading' }
  | {
      readonly kind: 'failed';
      readonly message: string;
      readonly retry: () => void;
    }
  | { readonly kind: 'ready'; readonly directory: WorkspaceDirectory };

/** Um membro como o `access` o devolve; o quadro injeta só o id e o nome. */
export interface DirectoryMember {
  readonly personId: string;
  readonly name: string;
  readonly email?: string;
  readonly roles?: readonly string[];
}

/** O que a lista lê do workspace: os papéis, quando a leitura os traz, e os membros. */
export interface DirectoryDetails {
  readonly roles?: readonly DirectoryEntry[];
  readonly members: readonly DirectoryMember[];
}

/**
 * O que o painel lê do `access` (`GET /access/workspaces/{id}`, que qualquer membro pode ler): os papéis e os membros
 * do workspace. O cliente do `access` e as pessoas que o quadro já recebe servem.
 */
export interface WorkspaceDetailsReader {
  readonly workspace: (
    workspaceId: string,
  ) => Promise<ApiResult<DirectoryDetails>>;
}

/** O `access` do painel, pelo BFF na própria origem. */
export const defaultWorkspaceReader: WorkspaceDetailsReader = createAccessApi();

export interface DirectorySource {
  readonly workspaceId: string;
  readonly reader: WorkspaceDetailsReader;
}

type LoadState =
  | { readonly kind: 'idle' }
  | { readonly kind: 'loading' }
  | { readonly kind: 'failed'; readonly message: string }
  | { readonly kind: 'ready'; readonly directory: WorkspaceDirectory };

interface DirectoryContextValue {
  readonly state: LoadState;
  /** Começa a leitura na primeira vez que um campo precisa da lista; depois disso, não faz nada. */
  readonly requestOnce: () => void;
  readonly load: () => void;
}

const DirectoryContext = createContext<DirectoryContextValue | null>(null);

const IDLE: LoadState = { kind: 'idle' };
const LOADING: LoadState = { kind: 'loading' };
const UNAVAILABLE: DirectoryReading = { kind: 'unavailable' };
const READING: DirectoryReading = { kind: 'loading' };

function byName(left: DirectoryEntry, right: DirectoryEntry): number {
  return left.name.localeCompare(right.name, 'pt-BR');
}

/** Os papéis pelo id e os membros pelo id interno da pessoa, cada um com o nome da tela, em ordem de nome. */
export function directoryOf(details: DirectoryDetails): WorkspaceDirectory {
  const roles: DirectoryEntry[] = [];
  for (const role of details.roles ?? []) {
    roles.push({ id: role.id, name: role.name });
  }
  const people: DirectoryEntry[] = [];
  const rolesByPerson = new Map<string, readonly string[]>();
  for (const member of details.members) {
    const name = displayNameOf({
      name: member.name,
      email: member.email ?? '',
    });
    people.push({ id: member.personId, name });
    rolesByPerson.set(member.personId, member.roles ?? []);
  }
  roles.sort(byName);
  people.sort(byName);
  return { roles, people, rolesByPerson };
}

/** O nome de um papel ou de uma pessoa pelo id, quando a lista o tem. */
export interface EntryNameParams {
  readonly entries: readonly DirectoryEntry[];
  readonly id: string;
}

export function entryName({
  entries,
  id,
}: EntryNameParams): string | undefined {
  return entries.find((entry) => entry.id === id)?.name;
}

export interface WorkspaceDirectoryProviderProps {
  readonly source: DirectorySource;
  readonly children: ReactNode;
}

/**
 * Lê os papéis e os membros do workspace na primeira vez que um campo pede a lista, e guarda o que leu para os blocos
 * seguintes. A falha fica como valor, com nova tentativa.
 */
export function WorkspaceDirectoryProvider({
  source,
  children,
}: Readonly<WorkspaceDirectoryProviderProps>) {
  const [state, setState] = useState<LoadState>(IDLE);
  const requested = useRef(false);

  const load = useCallback(() => {
    requested.current = true;
    setState(LOADING);
    void source.reader.workspace(source.workspaceId).then((result) => {
      setState(
        result.ok
          ? { kind: 'ready', directory: directoryOf(result.value) }
          : { kind: 'failed', message: accessErrorMessage(result.error) },
      );
    });
  }, [source]);

  const requestOnce = useCallback(() => {
    if (!requested.current) {
      load();
    }
  }, [load]);

  const value = useMemo(
    () => ({ state, requestOnce, load }),
    [state, requestOnce, load],
  );
  return (
    <DirectoryContext.Provider value={value}>
      {children}
    </DirectoryContext.Provider>
  );
}

/**
 * Os papéis e as pessoas do workspace ativo, para a tela que precisa deles: usar o hook começa a leitura. Fora de um
 * provedor (o editor, a caixa de tarefas ou o quadro de um workspace), a lista não existe.
 */
export function useWorkspaceDirectory(): DirectoryReading {
  const context = useContext(DirectoryContext);
  const requestOnce = context?.requestOnce;
  useEffect(() => {
    requestOnce?.();
  }, [requestOnce]);
  if (context === null) {
    return UNAVAILABLE;
  }
  const { state, load } = context;
  if (state.kind === 'failed') {
    return { kind: 'failed', message: state.message, retry: load };
  }
  if (state.kind === 'ready') {
    return state;
  }
  return READING;
}
