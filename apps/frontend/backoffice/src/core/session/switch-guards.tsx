'use client';

import {
  createContext,
  type ReactNode,
  type RefObject,
  useContext,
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
}

export interface SwitchGuardRegistry {
  readonly register: (id: string, guard: RefObject<SwitchGuard>) => () => void;
  /** As telas com alteração pendente agora. */
  readonly pending: () => readonly SwitchGuard[];
  readonly clear: () => void;
}

const SwitchGuardContext = createContext<SwitchGuardRegistry | null>(null);

function createRegistry(): SwitchGuardRegistry {
  const guards = new Map<string, RefObject<SwitchGuard>>();
  return {
    register: (id, guard) => {
      guards.set(id, guard);
      return () => {
        guards.delete(id);
      };
    },
    pending: () =>
      Array.from(guards.values(), (guard) => guard.current).filter(
        (guard) => guard.hasChanges,
      ),
    clear: () => guards.clear(),
  };
}

export interface SwitchGuardProviderProps {
  readonly children: ReactNode;
}

export function SwitchGuardProvider({
  children,
}: Readonly<SwitchGuardProviderProps>) {
  const [registry] = useState(createRegistry);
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
