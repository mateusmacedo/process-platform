import { EXIT_DATA_KEY, isDataKey } from '@/shared/process/data-keys';

import type { BlockKind, GraphNode } from './blocks';
import { REPETITION_ROOT, STEPS_ROOT } from './expression-roots';

/** Uma condição pronta, para quem desenha começar por ela. */
export interface CompletionExample {
  readonly label: string;
  readonly expression: string;
}

export interface CompletionExamplesParams {
  readonly kind: BlockKind;
  /** A chave da própria etapa, por onde a condição lê as respostas dela. */
  readonly stepKey: string;
}

/**
 * As condições de conclusão mais comuns.
 *
 * NOTE: as formas são as que o motor avalia: a contagem da repetição é um número decimal, e a de `size()`, um inteiro.
 */
export function completionExamples({
  kind,
  stepKey,
}: CompletionExamplesParams): readonly CompletionExample[] {
  const first: CompletionExample = {
    label: 'basta a primeira resposta',
    expression: `${REPETITION_ROOT}.concluidas >= 1.0`,
  };
  if (kind !== 'approval') {
    return [first];
  }
  const exits = `${STEPS_ROOT}.${stepKey}.${EXIT_DATA_KEY}`;
  const twoApprove: CompletionExample = {
    label: 'dois aprovam',
    expression: `size(${exits}.filter(s, s == "Aprovado")) >= 2`,
  };
  return [first, twoApprove];
}

export interface KeyToPinParams {
  readonly node: GraphNode;
  readonly stepKey: string;
  readonly condition: string;
}

/** A chave sugerida da etapa, quando a condição a cita e ninguém a escreveu: gravada, o nome pode mudar depois. */
export function keyToPin({
  node,
  stepKey,
  condition,
}: KeyToPinParams): string | undefined {
  const cited = condition.includes(`${STEPS_ROOT}.${stepKey}.`);
  return cited && !isDataKey(node.data.key?.trim()) ? stepKey : undefined;
}
