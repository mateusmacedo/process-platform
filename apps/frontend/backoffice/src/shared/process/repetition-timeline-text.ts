import type { TimelineEntry } from '@/shared/api/run-contract';

import {
  repetitionEndText,
  repetitionProblemText,
  repetitionStartText,
} from './repetition-text';
import { REPETITION_MODES } from './step-instance';
import {
  isCount,
  isFilledText,
  knownOption,
  optionalText,
} from './stored-values';

type FactText = (entry: TimelineEntry) => string;

function startedText({ body }: TimelineEntry): string {
  const mode = knownOption({ value: body.mode, options: REPETITION_MODES });
  const instances = body.instancesToGenerate;
  if (mode === undefined || !isCount(instances)) {
    return 'começou a se repetir';
  }
  return repetitionStartText({ mode, instances });
}

function endedText({ body }: TimelineEntry): string {
  const { ending, created, completed, terminated } = body;
  if (
    !isFilledText(ending) ||
    !isCount(created) ||
    !isCount(completed) ||
    !isCount(terminated)
  ) {
    return 'terminou de se repetir';
  }
  return repetitionEndText({ ending, created, completed, terminated });
}

function problemText({ body }: TimelineEntry): string {
  return repetitionProblemText(optionalText(body.message) ?? '');
}

const FACT_TEXTS: Readonly<Record<string, FactText>> = {
  'run.repetition-started.v1': startedText,
  'run.repetition-ended.v1': endedText,
  'run.repetition-problem.v1': problemText,
};

/** O fato da etapa que se repete, dito de dentro dela, sem o nome; `undefined` nos outros fatos. */
export function repetitionFactText(entry: TimelineEntry): string | undefined {
  return FACT_TEXTS[entry.type]?.(entry);
}

function onStep(text: FactText): FactText {
  return (entry) => {
    const { stepName, step } = entry.body;
    const name = optionalText(stepName) ?? optionalText(step) ?? 'sem nome';
    return `Etapa "${name}": ${text(entry)}`;
  };
}

/** O texto do começo, do fim e do problema da condição da etapa que se repete, pelo tipo do fato. */
export const REPETITION_TEXTS: Readonly<Record<string, FactText>> = {
  'run.repetition-started.v1': onStep(startedText),
  'run.repetition-ended.v1': onStep(endedText),
  'run.repetition-problem.v1': onStep(problemText),
};
