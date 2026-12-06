import { useMemo, useState } from 'react';

import type { BoardCommands } from './board-commands';
import { archiveCommands } from './commands/archive-commands';
import { cardCommands } from './commands/card-commands';
import { cardDataCommands } from './commands/card-data-commands';
import { cardTypeCommands } from './commands/card-type-commands';
import type {
  BoardChange,
  CommandContext,
  LanesOnlyChange,
} from './commands/command-context';
import { labelCommands } from './commands/label-commands';
import { laneCommands } from './commands/lane-commands';
import { linkCommands } from './commands/link-commands';
import { processCommands } from './commands/process-commands';
import type { BoardLabel, BoardLane } from './model/board';
import { applyChange, changeRefusal } from './model/board-change';
import { configureBoard } from './model/board-settings';
import { createBoard } from './model/board-state';
import { startHistory } from './model/history';
import type { BoardStore } from './store/board-store';
import { createBrowserBoardStore } from './store/browser-board-store';
import type { BoardState } from './use-board';
import { useBoardStorage } from './use-board-storage';

export interface UseDocumentBoardParams {
  readonly initialLanes: readonly BoardLane[];
  readonly initialLabels?: readonly BoardLabel[];
  /** Chave do quadro no navegador: sem `store`, é nela que o quadro é gravado. */
  readonly storageKey?: string;
  /** Onde o quadro é lido e gravado; sem ele e sem `storageKey`, o quadro vive só na memória. */
  readonly store?: BoardStore;
  /** O quadro recusou uma mudança (uma regra da coluna de conclusão, uma etapa que não dá para delegar). */
  readonly onRefused?: (text: string) => void;
  /** Nome de quem escreve os comentários. */
  readonly author: string;
}

/**
 * Quadro guardado inteiro, como documento: em `store`, quando ele vem, ou no navegador, com `storageKey`. As regras do
 * quadro rodam aqui, na tela. O servidor e a primeira renderização usam o quadro inicial; depois de montar, o quadro
 * gravado e válido o substitui.
 */
export function useDocumentBoard(params: UseDocumentBoardParams): BoardState {
  const { initialLanes, initialLabels, storageKey, store, onRefused } = params;
  const [history, setHistory] = useState(() =>
    startHistory(createBoard({ lanes: initialLanes, labels: initialLabels })),
  );
  const board = history.present;

  const browserStore = useMemo(
    () =>
      storageKey && !store ? createBrowserBoardStore(storageKey) : undefined,
    [storageKey, store],
  );
  const storage = useBoardStorage({
    store: store ?? browserStore,
    board,
    onStoredBoard: (stored) => setHistory(startHistory(stored)),
  });

  function refuse(text: string) {
    onRefused?.(text);
  }

  /** Pede a mudança; `false` quando as regras do quadro a recusaram, e a tela já recebeu o motivo. */
  function commit(change: BoardChange): boolean {
    const { key } = change;
    const rules = change.rules ?? true;
    // WHY: a recusa das regras do quadro é conferida aqui, com o quadro da tela, para a tela poder dizer o motivo; o
    // `applyChange` confere de novo com o quadro do momento, e é ele que decide.
    const refusal = rules
      ? changeRefusal({ history, next: change.update(board), key })
      : undefined;
    if (refusal !== undefined) {
      refuse(refusal);
      return false;
    }
    setHistory((current) => {
      const next = applyChange({
        history: current,
        next: change.update(current.present),
        key,
        log: change.log ?? true,
        at: new Date().toISOString(),
        rules,
      });
      return change.fresh && next !== current
        ? startHistory(next.present)
        : next;
    });
    return true;
  }

  function commitLanes(change: LanesOnlyChange) {
    commit({
      key: change.key,
      update: (current) => {
        const lanes = change.update(current.lanes);
        if (lanes === current.lanes) {
          return current;
        }
        return { ...current, lanes };
      },
    });
  }

  const context: CommandContext = {
    board,
    commit,
    commitLanes,
    refuse,
    author: params.author,
  };
  const commands: BoardCommands = {
    ...laneCommands(context),
    ...cardCommands(context),
    ...cardDataCommands(context),
    ...labelCommands(context),
    ...cardTypeCommands(context),
    ...archiveCommands(context),
    ...processCommands(context),
    ...linkCommands(context),
    configure: (settings) =>
      commit({
        update: (current) => configureBoard({ board: current, ...settings }),
      }),
  };

  return { board, loaded: storage.loaded, storage, commands };
}
