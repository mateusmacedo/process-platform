import type {
  AutomatedMoveAtCapacity,
  BindingData,
  ManualColumnChanges,
} from '@/shared/api/binding-contract';
import type { BoundStart } from '@/shared/api/binding-trigger-contract';
import { startEventText } from '@/shared/process/start-text';

import type { BoardCardType, BoardLane } from '../model/board';
import { DEFAULT_CARD_TYPE_NAME } from '../model/card-types';

const MISSING_COLUMN = 'uma coluna que não existe mais';
const MISSING_TYPE = 'um tipo que não existe mais';
const UNKNOWN_PROCESS = 'Processo fora do catálogo';

export const MANUAL_CHANGES_TEXT: Readonly<
  Record<ManualColumnChanges, string>
> = {
  allowed: 'Permitido, menos para as colunas protegidas',
  blocked: 'Bloqueado enquanto o processo corre',
};

export const AT_CAPACITY_TEXT: Readonly<
  Record<AutomatedMoveAtCapacity, string>
> = {
  wait: 'Esperar uma vaga',
  exceed: 'Passar do limite',
};

/** O que a tela conhece do quadro para dar nome às colunas e aos tipos do vínculo. */
export interface BoardNames {
  readonly lanes: readonly BoardLane[];
  readonly cardTypes: readonly BoardCardType[];
}

interface ColumnNameParams {
  readonly names: BoardNames;
  readonly columnId: string;
}

export function columnName({ names, columnId }: ColumnNameParams): string {
  const lane = names.lanes.find((candidate) => candidate.id === columnId);
  return lane?.title ?? MISSING_COLUMN;
}

interface CardTypeTextParams {
  readonly names: BoardNames;
  readonly binding: BindingData;
}

function cardTypeText({ names, binding }: CardTypeTextParams): string {
  const { cardTypeMatch, cardTypeId } = binding.trigger;
  if (cardTypeMatch === 'any') {
    return 'um cartão de qualquer tipo';
  }
  if (cardTypeMatch === 'default') {
    return `um cartão do tipo ${DEFAULT_CARD_TYPE_NAME}`;
  }
  const type = names.cardTypes.find((candidate) => candidate.id === cardTypeId);
  return `um cartão do tipo ${type?.name ?? MISSING_TYPE}`;
}

export interface BindingTextParams {
  readonly binding: BindingData;
  readonly names: BoardNames;
  /** O nome do processo no catálogo; sem ele, o processo saiu do catálogo. */
  readonly processName?: string;
}

/**
 * O vínculo em frases: o processo, quando ele começa, os marcos, a coluna cheia, as colunas protegidas e o movimento
 * manual.
 */
export interface BindingText {
  readonly title: string;
  readonly lines: readonly string[];
}

function milestonesLine({ binding, names }: BindingTextParams): string {
  if (binding.milestones.length === 0) {
    return 'Marcos: nenhum leva o cartão a outra coluna.';
  }
  const parts: string[] = [];
  for (const target of binding.milestones) {
    const column = columnName({ names, columnId: target.columnId });
    parts.push(`${target.milestone} leva o cartão para ${column}`);
  }
  return `Marcos: ${parts.join('; ')}.`;
}

interface AtCapacityLinesParams {
  readonly binding: BindingData;
  readonly atCapacity: string;
}

/** A opção da coluna cheia só diz algo quando algum marco leva o cartão a uma coluna. */
function atCapacityLines(params: AtCapacityLinesParams): readonly string[] {
  if (params.binding.milestones.length === 0) {
    return [];
  }
  return [
    `Quando a coluna do marco estiver cheia: ${params.atCapacity.toLowerCase()}.`,
  ];
}

function guardedLine({ binding, names }: BindingTextParams): string {
  if (binding.guardedColumnIds.length === 0) {
    return 'Colunas protegidas: nenhuma.';
  }
  const columns: string[] = [];
  for (const columnId of binding.guardedColumnIds) {
    columns.push(columnName({ names, columnId }));
  }
  return `Colunas protegidas: ${columns.join(', ')}.`;
}

/** Cada Início por evento com o que o dispara: "Todo mês (Tempo); Pedido (Mensagem pedido.recebido)". */
export function startsText(
  starts: readonly Omit<BoundStart, 'nodeId'>[],
): string {
  return starts
    .map((start) => `${start.name} (${startEventText(start)})`)
    .join('; ');
}

function triggerLine({ binding, names }: BindingTextParams): string {
  const { kind, columnId, starts = [] } = binding.trigger;
  const column = columnName({ names, columnId });
  if (kind === 'column') {
    return `Começa quando uma pessoa põe ${cardTypeText({ names, binding })} em ${column}.`;
  }
  const by = starts.length === 0 ? 'por evento' : `por ${startsText(starts)}`;
  return `Começa sozinho ${by}, e o cartão nasce em ${column}.`;
}

export function bindingText(params: BindingTextParams): BindingText {
  const { binding, processName } = params;
  const manual = MANUAL_CHANGES_TEXT[binding.manualColumnChangesDuringRun];
  const atCapacity = AT_CAPACITY_TEXT[binding.onAutomatedMoveAtCapacity];
  return {
    title: `${processName ?? UNKNOWN_PROCESS}, versão ${binding.processVersion}`,
    lines: [
      triggerLine(params),
      milestonesLine(params),
      ...atCapacityLines({ binding, atCapacity }),
      guardedLine(params),
      `Mudar o cartão de coluna à mão durante o processo: ${manual.toLowerCase()}.`,
    ],
  };
}
