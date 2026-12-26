import { currentBindings } from './bindings';
import type { ProcessStartRecord, RunTrigger } from './execution-port';
import { newId } from './handler';
import type {
  BindingRecord,
  BoardRecord,
  CardRecord,
  ColumnRecord,
} from './records';
import { servesCard } from './run-guards';
import type { BoardWorld } from './world';

export interface TriggerCheck {
  readonly board: BoardRecord;
  readonly card: CardRecord;
  /** A coluna em que o card entrou ou nasceu. */
  readonly column: ColumnRecord;
}

/** O vínculo em uso que começa uma execução quando o card entra na coluna; `undefined` sem nenhum. */
export function triggeredBinding({
  board,
  card,
  column,
}: TriggerCheck): BindingRecord | undefined {
  if (card.run !== null) {
    return undefined;
  }
  return currentBindings(board).find(
    (binding) =>
      binding.trigger.kind === 'column' &&
      binding.trigger.columnId === column.id &&
      servesCard({ binding, card }),
  );
}

export interface ReservationParams {
  readonly card: CardRecord;
  readonly binding: BindingRecord;
}

/** O card com a execução reservada no vínculo, ainda sem gravar: o `runId` nasce no `board`, como no serviço. */
export function withReservedRun({
  card,
  binding,
}: ReservationParams): CardRecord {
  return {
    ...card,
    run: {
      runId: newId('run'),
      bindingKey: binding.bindingKey,
      bindingVersion: binding.version,
    },
  };
}

export interface StartParams {
  readonly world: BoardWorld;
  /** O card já gravado com a reserva. */
  readonly card: CardRecord;
  readonly binding: BindingRecord;
  readonly trigger: RunTrigger;
  /** O Início que o evento disparou; no por coluna e no à mão, vale o que o vínculo escolheu. */
  readonly start?: ProcessStartRecord;
}

const SYSTEM_ACTOR = 'system';

/** O Início escolhido no vínculo por coluna; `undefined` quando a versão tem um só e a pessoa não escolheu. */
function chosenStart({
  world,
  binding,
}: Pick<StartParams, 'world' | 'binding'>): ProcessStartRecord | undefined {
  const { processId, processVersion, trigger } = binding;
  if (trigger.startNodeId === undefined) {
    return undefined;
  }
  return world.execution
    .startsOf({ processId, version: processVersion })
    .find(({ nodeId }) => nodeId === trigger.startNodeId);
}

/** Pede ao `run` o início da execução reservada, como a mensagem que o `board` grava junto da reserva. */
export function startReservedRun({
  world,
  card,
  binding,
  trigger,
  start = chosenStart({ world, binding }),
}: StartParams): void {
  if (card.run === null) {
    return;
  }
  world.execution.startRun({
    runId: card.run.runId,
    card,
    binding,
    trigger,
    start,
    actor: trigger === 'event' ? SYSTEM_ACTOR : world.actor,
  });
}
