import type { RepetitionTrailEffect } from '@/shared/api/process-simulation-repetition-contract';
import {
  repetitionEndText,
  repetitionProblemText,
  repetitionStartText,
} from '@/shared/process/repetition-text';

const STOPPED_TEXT = 'a quantidade de instâncias não se calculou';

/** O que aconteceu com a etapa que se repete, dito de dentro dela, sem o nome e sem o ponto final. */
export function repetitionDetail(effect: RepetitionTrailEffect): string {
  switch (effect.type) {
    case 'repetition-started':
      return repetitionStartText(effect);
    case 'repetition-ended':
      return repetitionEndText(effect);
    case 'repetition-problem':
      return repetitionProblemText(effect.message);
    case 'repetition-stopped':
      return effect.message === ''
        ? STOPPED_TEXT
        : `${STOPPED_TEXT}: ${effect.message}`;
  }
}

function withoutFinalStop(text: string): string {
  return text.endsWith('.') ? text.slice(0, -1) : text;
}

/** A linha da trilha sobre a etapa que se repete; a origem que para a etapa diz o que isso vira na execução. */
export function repetitionLine(effect: RepetitionTrailEffect): string {
  const detail = withoutFinalStop(repetitionDetail(effect));
  const line = `${effect.name}: ${detail}`;
  return effect.type === 'repetition-stopped'
    ? `${line}; na execução, abre uma intervenção.`
    : `${line}.`;
}
