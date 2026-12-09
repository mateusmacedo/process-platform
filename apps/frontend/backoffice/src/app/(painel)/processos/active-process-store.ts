/** Processo aberto por último nesta aba, para o editor voltar a ele. É conveniência: falhar é o mesmo que esquecer. */
export interface ActiveProcessStore {
  /** Id do processo aberto por último; `null` sem registro ou com o armazenamento bloqueado. */
  readonly load: () => string | null;
  readonly save: (definitionId: string) => void;
}

export const ACTIVE_PROCESS_KEY = 'backoffice:processos:ativo';

/**
 * Adaptador sobre o `sessionStorage`, que vale só para a aba.
 *
 * WHY: armazenamento bloqueado é o mesmo que não ter registro, então a leitura devolve `null` e o editor abre o primeiro
 * processo; e, sem o registro, a próxima abertura desta aba só não volta ao mesmo processo, então a gravação falha sem
 * avisar.
 */
export function createSessionActiveProcessStore(
  key: string = ACTIVE_PROCESS_KEY,
): ActiveProcessStore {
  return {
    load() {
      try {
        return window.sessionStorage.getItem(key);
      } catch {
        return null;
      }
    },
    save(definitionId) {
      try {
        window.sessionStorage.setItem(key, definitionId);
      } catch {}
    },
  };
}
