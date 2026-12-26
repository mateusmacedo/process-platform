/** Por onde a simulação pode começar: cada Início sem gatilho e cada evento dos Inícios por evento. */
import type { SimulationStart } from '@/shared/api/process-simulation-start-contract';
import type { ProcessStart, StartEvent } from '@/shared/process/process-starts';
import { startEventText } from '@/shared/process/start-text';

export interface SimulationChoice {
  readonly key: string;
  readonly label: string;
  /** Ausente no Início sem gatilho. */
  readonly event?: StartEvent;
  readonly start: SimulationStart;
}

function choicesOf({
  nodeId,
  name,
  events,
}: ProcessStart): readonly SimulationChoice[] {
  if (events.length === 0) {
    return [{ key: nodeId, label: `${name}: sem gatilho`, start: { nodeId } }];
  }
  return events.map((event) => ({
    key: `${nodeId}:${event.definitionId}`,
    label: `${name}: ${startEventText(event)}`,
    event,
    start: { nodeId, definitionId: event.definitionId },
  }));
}

/**
 * As escolhas, na ordem do desenho; nenhuma quando não há o que escolher: sem Início, em que o serviço diz o motivo, e
 * com um só Início sem gatilho, por onde a simulação começa sozinha.
 */
export function simulationChoices(
  starts: readonly ProcessStart[],
): readonly SimulationChoice[] {
  const choices = starts.flatMap(choicesOf);
  const alone = choices.length === 1 && choices[0]?.event === undefined;
  return alone ? [] : choices;
}
