import { currentBindings } from './bindings';
import type { RunTrigger } from './execution-port';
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
      binding.trigger.columnId === column.id && servesCard({ binding, card }),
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
}

/** Pede ao `run` o início da execução reservada, como a mensagem que o `board` grava junto da reserva. */
export function startReservedRun({
  world,
  card,
  binding,
  trigger,
}: StartParams): void {
  if (card.run === null) {
    return;
  }
  world.execution.startRun({
    runId: card.run.runId,
    card,
    binding,
    trigger,
    actor: world.actor,
  });
}
