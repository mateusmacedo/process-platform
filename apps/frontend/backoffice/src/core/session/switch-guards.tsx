'use client';

import {
  createContext,
  type ReactNode,
  type RefObject,
  useContext,
  useEffect,
  useId,
  useInsertionEffect,
  useRef,
  useState,
} from 'react';

/** O que uma tela tem por gravar quando a pessoa pede a troca de espaço. */
export interface SwitchGuard {
  readonly hasChanges: boolean;
  /** Grava o que falta e devolve se deu certo; sem ela, só dá para descartar ou desistir. */
  readonly save?: () => Promise<boolean>;
  /** Abandona o que ainda não saiu e espera o envio em andamento; sem ela, descartar é só sair da tela. */
  readonly discard?: () => Promise<void>;
}

export interface SwitchGuardRegistry {
  readonly register: (id: string, guard: RefObject<SwitchGuard>) => () => void;
  /** As telas com alteração pendente agora. */
  readonly pending: () => readonly SwitchGuard[];
  /** Marca um diálogo de troca como aberto e devolve quem desmarca. */
  readonly openDialog: () => () => void;
  readonly hasOpenDialog: () => boolean;
  /**
   * Esquece os diálogos e o que as telas tinham pendente, para a saída confirmada não ser segurada; a tela que continuar
   * montada volta a valer no desenho seguinte dela.
   */
  readonly clear: () => void;
}

const SwitchGuardContext = createContext<SwitchGuardRegistry | null>(null);

function createRegistry(): SwitchGuardRegistry {
  const guards = new Map<string, RefObject<SwitchGuard>>();
  const dialogs = new Set<symbol>();
  const dismissed = new WeakSet<SwitchGuard>();
  return {
    register: (id, guard) => {
      guards.set(id, guard);
      return () => {
        guards.delete(id);
      };
    },
    pending: () =>
      Array.from(guards.values(), (guard) => guard.current).filter(
        (guard) => guard.hasChanges && !dismissed.has(guard),
      ),
    openDialog: () => {
      const dialog = Symbol();
      dialogs.add(dialog);
      return () => {
        dialogs.delete(dialog);
      };
    },
    hasOpenDialog: () => dialogs.size > 0,
    clear: () => {
      for (const guard of guards.values()) {
        dismissed.add(guard.current);
      }
      dialogs.clear();
    },
  };
}

// WHY: um ouvinte só, sobre o registro, também vale para o rascunho da tela que o Next mantém escondida.
function useLeavingWarning(registry: SwitchGuardRegistry): void {
  useEffect(() => {
    function warn(event: BeforeUnloadEvent): void {
      if (registry.pending().length > 0) {
        event.preventDefault();
        event.returnValue = true;
      }
    }
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [registry]);
}

export interface SwitchGuardProviderProps {
  readonly children: ReactNode;
}

export function SwitchGuardProvider({
  children,
}: Readonly<SwitchGuardProviderProps>) {
  const [registry] = useState(createRegistry);
  useLeavingWarning(registry);
  return <SwitchGuardContext value={registry}>{children}</SwitchGuardContext>;
}

export function useSwitchGuards(): SwitchGuardRegistry | null {
  return useContext(SwitchGuardContext);
}

/**
 * Inscreve a tela para a troca de espaço perguntar antes de descartar. Sem o provedor, não faz nada.
 *
 * WHY: o Next esconde com `<Activity>` a tela que a pessoa deixou, e o rascunho dela continua vivo. Os efeitos comuns
 * são desfeitos ao esconder; o de inserção não, e a inscrição vale enquanto o rascunho existir.
 */
export function useSwitchGuard(guard: SwitchGuard): void {
  const registry = useSwitchGuards();
  const id = useId();
  const current = useRef(guard);
  useInsertionEffect(() => {
    current.current = guard;
  });
  useInsertionEffect(() => registry?.register(id, current), [registry, id]);
}
