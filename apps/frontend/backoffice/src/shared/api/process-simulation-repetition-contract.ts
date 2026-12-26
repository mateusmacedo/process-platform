/** Os acontecimentos da trilha da simulação sobre a etapa que se repete: o começo, o fim e o que não se calculou. */
import type {
  RepetitionEnd,
  RepetitionStart,
} from '@/shared/process/repetition-text';

interface RepetitionEffectOnStep {
  readonly step: string;
  readonly name: string;
}

export interface RepetitionStartedEffect
  extends RepetitionEffectOnStep,
    RepetitionStart {
  readonly type: 'repetition-started';
}

export interface RepetitionEndedEffect
  extends RepetitionEffectOnStep,
    RepetitionEnd {
  readonly type: 'repetition-ended';
}

/** A condição de conclusão não se calculou e valeu como falsa: a etapa segue esperando as instâncias. */
export interface RepetitionProblemEffect extends RepetitionEffectOnStep {
  readonly type: 'repetition-problem';
  readonly message: string;
}

/** A origem não se calculou e a etapa parou sem abrir instância; na execução, isso abre uma intervenção. */
export interface RepetitionStoppedEffect extends RepetitionEffectOnStep {
  readonly type: 'repetition-stopped';
  readonly message: string;
}

export type RepetitionTrailEffect =
  | RepetitionStartedEffect
  | RepetitionEndedEffect
  | RepetitionProblemEffect
  | RepetitionStoppedEffect;
