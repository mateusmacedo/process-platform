import type { BoardRuleName } from '@/shared/api/board-contract';

import type { ConfigureSettings } from './board-commands';
import type { Board, BoardRules } from './model/board';
import { isValidKeyPrefix, normalizeKeyPrefix } from './model/config';
import type { BoardIntent } from './store/board-intents';
import type { BoardCommandStore } from './store/board-store';

const RULE_NAMES: readonly BoardRuleName[] = [
  'parentWaitsChildren',
  'parentFollowsChildren',
  'doneWaitsProcess',
  'processEndMovesCard',
  'doneWaitsBlockers',
  'childInherits',
];

interface ConfigurePart {
  /** Nome da parte, para dizer qual não foi salva. */
  readonly part: string;
  readonly intent: BoardIntent;
}

/** A configuração pedida na janela, sobre o quadro como está na tela. */
export interface ConfigureRequest {
  readonly board: Board;
  readonly settings: ConfigureSettings;
}

function prefixPart({ board, settings }: ConfigureRequest): ConfigurePart[] {
  if (settings.keyPrefix === undefined) {
    return [];
  }
  const codePrefix = normalizeKeyPrefix(settings.keyPrefix);
  if (!isValidKeyPrefix(codePrefix) || codePrefix === board.config.keyPrefix) {
    return [];
  }
  return [
    {
      part: 'o prefixo do código',
      intent: { kind: 'code-prefix', codePrefix },
    },
  ];
}

function donePart({ board, settings }: ConfigureRequest): ConfigurePart[] {
  const { doneLaneId } = settings;
  if (
    doneLaneId === undefined ||
    (doneLaneId ?? undefined) === board.config.doneLaneId
  ) {
    return [];
  }
  return [
    {
      part: 'a coluna de conclusão',
      intent: { kind: 'done-column', columnId: doneLaneId },
    },
  ];
}

function ruleParts({ board, settings }: ConfigureRequest): ConfigurePart[] {
  const { rules } = settings;
  if (rules === undefined) {
    return [];
  }
  const current: BoardRules = board.config.rules ?? {};
  const parts: ConfigurePart[] = [];
  for (const rule of RULE_NAMES) {
    const enabled = rules[rule] === true;
    if (enabled !== (current[rule] === true)) {
      parts.push({
        part: 'uma regra do quadro',
        intent: { kind: 'rule', rule, enabled },
      });
    }
  }
  return parts;
}

function bindingsPart({ board, settings }: ConfigureRequest): ConfigurePart[] {
  const { startBindings } = settings;
  if (
    startBindings === undefined ||
    startBindings === board.config.startBindings
  ) {
    return [];
  }
  return [
    {
      part: 'os inícios automáticos de processo',
      intent: {
        kind: 'legacy-bindings',
        startBindings,
        processes: board.processes ?? [],
      },
    },
  ];
}

/** Um comando por parte da configuração que mudou, na ordem da janela. */
export function configureParts(request: ConfigureRequest): ConfigurePart[] {
  return [
    ...prefixPart(request),
    ...donePart(request),
    ...ruleParts(request),
    ...bindingsPart(request),
  ];
}

export interface ServiceConfigureParams {
  readonly store: Pick<BoardCommandStore, 'send'>;
  /** O quadro como está na tela agora. */
  readonly board: Board;
  /** Avisa a tela da recusa, com o motivo em uma frase. */
  readonly refuse: (text: string) => void;
}

/** A janela "Configurar quadro" manda um comando por parte que mudou e diz qual parte não foi salva. */
export function serviceConfigure(
  params: ServiceConfigureParams,
): (settings: ConfigureSettings) => void {
  const { store, board, refuse } = params;
  return (settings) => {
    for (const { part, intent } of configureParts({ board, settings })) {
      void store.send(intent).then((outcome) => {
        if (outcome.kind === 'refused') {
          refuse(`Não foi possível salvar ${part}: ${outcome.message}`);
        }
      });
    }
  };
}
