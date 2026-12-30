/** Chave do `history.state` com a posição da entrada no histórico desta aba. */
export const HISTORY_POSITION_KEY = 'backofficeHistoryPosition';

/** Um voltar ou avançar que ainda pode ser desfeito. */
export interface HeldTraversal {
  /** O endereço para onde o navegador ia. */
  readonly url: string;
  /** Refaz o voltar ou avançar; chame só quando nada mais o segurar. */
  readonly resume: () => void;
}

/** Devolve `true` para segurar o voltar ou avançar: a tela atual e o endereço dela ficam como estavam. */
export type TraversalGate = (traversal: HeldTraversal) => boolean;

interface HistoryPosition {
  gate?: TraversalGate;
  readonly uninstall: () => void;
}

let installed: HistoryPosition | undefined;

function positionOf(state: unknown): number | undefined {
  if (typeof state !== 'object' || state === null) {
    return undefined;
  }
  const position = (state as Record<string, unknown>)[HISTORY_POSITION_KEY];
  return typeof position === 'number' ? position : undefined;
}

// WHY: um estado `null` fica `null`; um objeto só com a posição faria o Next recarregar a página ao voltar a ele.
function stamped(state: unknown, position: number): unknown {
  if (typeof state !== 'object' || state === null) {
    return state;
  }
  return { ...state, [HISTORY_POSITION_KEY]: position };
}

/**
 * WHY: o `popstate` não diz para que lado nem quantas entradas o navegador andou, e desfazer pede o número exato. Cada
 * entrada leva a própria posição no `history.state`, gravada por cima de `pushState` e `replaceState`.
 *
 * WHY: o ouvinte é de captura para correr antes do do roteador, também no `window`; segurar o evento ali deixa o
 * roteador sem saber da saída, com a tela montada.
 */
function createHistoryPosition(): HistoryPosition {
  const { history } = window;
  const originalPush = history.pushState;
  const originalReplace = history.replaceState;
  let position = positionOf(history.state) ?? 0;
  let lastState: unknown = history.state;
  let returningTo: number | undefined;

  function replaceState(state: unknown, unused: string, url?: string | URL) {
    position = positionOf(history.state) ?? position;
    lastState = stamped(state, position);
    originalReplace.call(history, lastState, unused, url);
  }

  function pushState(state: unknown, unused: string, url?: string | URL) {
    position = (positionOf(history.state) ?? position) + 1;
    lastState = stamped(state, position);
    originalPush.call(history, lastState, unused, url);
  }

  // WHY: o clique numa âncora cria uma entrada sem estado; ela herda o da anterior para também ter posição.
  function adoptAnchorEntry() {
    position += 1;
    lastState = stamped(lastState, position);
    originalReplace.call(history, lastState, '', window.location.href);
  }

  function handleReturn(event: PopStateEvent, origin: number) {
    const current = positionOf(event.state);
    if (current === undefined) {
      returningTo = undefined;
      return;
    }
    event.stopImmediatePropagation();
    if (current === origin) {
      returningTo = undefined;
      return;
    }
    history.go(origin - current);
  }

  function handleTraversal(event: PopStateEvent, destination: number) {
    const origin = position;
    const steps = destination - origin;
    const held =
      steps !== 0 &&
      controller.gate?.({
        url: window.location.href,
        resume: () => history.go(steps),
      });
    if (!held) {
      position = destination;
      lastState = event.state;
      return;
    }
    event.stopImmediatePropagation();
    returningTo = origin;
    history.go(-steps);
  }

  function handlePopState(event: PopStateEvent) {
    if (returningTo !== undefined) {
      handleReturn(event, returningTo);
      return;
    }
    if (!event.state) {
      adoptAnchorEntry();
      return;
    }
    const destination = positionOf(event.state);
    if (destination !== undefined) {
      handleTraversal(event, destination);
    }
  }

  const controller: HistoryPosition = {
    uninstall: () => {
      window.removeEventListener('popstate', handlePopState, true);
      history.pushState = originalPush;
      history.replaceState = originalReplace;
      installed = undefined;
    },
  };

  history.pushState = pushState;
  history.replaceState = replaceState;
  window.addEventListener('popstate', handlePopState, true);
  if (positionOf(history.state) === undefined) {
    originalReplace.call(history, stamped(history.state, position), '');
  }
  return controller;
}

/** Passa a numerar as entradas do histórico; repetir não faz nada. Devolve quem desfaz. */
export function installHistoryPosition(): () => void {
  installed ??= createHistoryPosition();
  return installed.uninstall;
}

/** Pergunta a `gate` antes de o voltar ou avançar chegar ao roteador; devolve quem retira a pergunta. */
export function guardTraversals(gate: TraversalGate): () => void {
  installHistoryPosition();
  const controller = installed as HistoryPosition;
  controller.gate = gate;
  return () => {
    if (controller.gate === gate) {
      controller.gate = undefined;
    }
  };
}
