import type { BlockData, Schedule } from './blocks';
import {
  readDefinitionRefs,
  readEventDefinitions,
  readEventInputs,
  readEventOutputs,
} from './draft-event-definitions';
import { readChannel, readDuration, readOutcome } from './draft-legacy';
import {
  isCancelPropagation,
  isExceptionTrigger,
  isExpiryPolicy,
  isNumber,
  isStartTrigger,
  isTimerMode,
  type Reading,
  readBoolean,
  readChecked,
  readText,
} from './draft-reading';
import { readRepetition } from './draft-repetition';
import {
  readAssignee,
  readBranches,
  readCalled,
  readCandidates,
  readDefaultBranch,
  readFields,
  readMappings,
} from './draft-structures';
import { isDateTime, isSchedule } from './fields';

export interface SanitizeParams {
  readonly raw: Record<string, unknown>;
  readonly label: string;
}

export interface SanitizedData {
  readonly data: BlockData;
  readonly adjusted: number;
}

/**
 * Dados do bloco lidos de um rascunho: cada campo passa pela mesma regra da tela, e o que não for válido sai. Valores
 * em texto da versão 1 (prazos, durações, desfecho, canal) e o canal que levava nome de produto são convertidos quando
 * reconhecíveis. Devolve também quantos campos foram ajustados, para a tela avisar.
 */
export function sanitizeBlockData({
  raw,
  label,
}: SanitizeParams): SanitizedData {
  let adjusted = 0;
  function take<T>(reading: Reading<T>): T | undefined {
    if (reading.adjusted) {
      adjusted += 1;
    }
    return reading.value;
  }
  const branches = take(readBranches(raw.branches));
  const outcome = readOutcome(raw);
  const data: BlockData = {
    label,
    description: take(readText(raw.description)),
    laneId: take(readText(raw.laneId)),
    branches,
    defaultBranchId: take(
      readDefaultBranch({ value: raw.defaultBranchId, branches }),
    ),
    trigger: take(readChecked({ value: raw.trigger, isValid: isStartTrigger })),
    schedule: take(
      readChecked<Schedule>({ value: raw.schedule, isValid: isSchedule }),
    ),
    triggerMessage: take(readText(raw.triggerMessage)),
    role: take(readText(raw.role)),
    assignee: take(readAssignee(raw.assignee)),
    candidates: take(readCandidates(raw.candidates)),
    instructions: take(readText(raw.instructions)),
    expectedResult: take(readText(raw.expectedResult)),
    milestone: take(readText(raw.milestone)),
    dueIn: take(readDuration(raw.dueIn)),
    onExpiry: take(
      readChecked({ value: raw.onExpiry, isValid: isExpiryPolicy }),
    ),
    expiryAssignee: take(readAssignee(raw.expiryAssignee)),
    compensation: take(readText(raw.compensation)),
    compensationAssignee: take(readAssignee(raw.compensationAssignee)),
    system: take(readText(raw.system)),
    operation: take(readText(raw.operation)),
    inputs: take(readText(raw.inputs)),
    outputs: take(readText(raw.outputs)),
    recipient: take(readText(raw.recipient)),
    channel: take(readChannel(raw.channel)),
    content: take(readText(raw.content)),
    activityType: take(readText(raw.activityType)),
    connectionId: take(readText(raw.connectionId)),
    messageRef: take(readText(raw.messageRef)),
    operationRef: take(readText(raw.operationRef)),
    outputKey: take(readText(raw.outputKey)),
    inputMappings: take(readMappings(raw.inputMappings)),
    scriptFormat: take(readText(raw.scriptFormat)),
    script: take(readText(raw.script)),
    eventName: take(readText(raw.eventName)),
    deadline: take(readDuration(raw.deadline)),
    timerMode: take(
      readChecked({ value: raw.timerMode, isValid: isTimerMode }),
    ),
    duration: take(readDuration(raw.duration)),
    until: take(readChecked({ value: raw.until, isValid: isDateTime })),
    pairId: take(readText(raw.pairId)),
    exceptionTrigger: take(
      readChecked({ value: raw.exceptionTrigger, isValid: isExceptionTrigger }),
    ),
    timeout: take(readDuration(raw.timeout)),
    interrupting: take(readBoolean(raw.interrupting)),
    eventDefinitions: take(readEventDefinitions(raw.eventDefinitions)),
    eventDefinitionRefs: take(readDefinitionRefs(raw.eventDefinitionRefs)),
    eventInputs: take(readEventInputs(raw.eventInputs)),
    eventOutputs: take(readEventOutputs(raw.eventOutputs)),
    goal: take(readText(raw.goal)),
    called: take(readCalled(raw.called)),
    cancelPropagation: take(
      readChecked({
        value: raw.cancelPropagation,
        isValid: isCancelPropagation,
      }),
    ),
    outcome: take(outcome.outcome),
    outcomeLabel: take(outcome.outcomeLabel),
    fields: take(readFields(raw.fields)),
    key: take(readText(raw.key)),
    automatic: take(readBoolean(raw.automatic)),
    dataInputs: take(readMappings(raw.dataInputs)),
    dataOutputs: take(readMappings(raw.dataOutputs)),
    maxPasses: take(readChecked({ value: raw.maxPasses, isValid: isNumber })),
    source: take(readText(raw.source)),
    maxConcurrency: take(
      readChecked({ value: raw.maxConcurrency, isValid: isNumber }),
    ),
    subject: take(readText(raw.subject)),
    priority: take(readText(raw.priority)),
    collection: take(readBoolean(raw.collection)),
    itemRef: take(readText(raw.itemRef)),
    repetition: take(readRepetition(raw.repetition)),
  };
  return { data: withoutEmpty(data), adjusted };
}

/** Tira as chaves sem valor, para o rascunho regravado ficar igual ao que a tela produz. */
function withoutEmpty(data: BlockData): BlockData {
  let result: BlockData = { label: data.label };
  for (const [key, value] of Object.entries(data)) {
    if (value !== undefined) {
      result = { ...result, [key]: value };
    }
  }
  return result;
}
