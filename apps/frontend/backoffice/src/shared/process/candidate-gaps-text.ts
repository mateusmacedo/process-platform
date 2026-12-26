import type { TimelineEntry } from '@/shared/api/run-contract';
import { DIRECTORY_CANDIDATE_KINDS } from '@/shared/api/task-candidates-contract';

import { isFilledText, isRecord, knownOption } from './stored-values';
import { CANDIDATE_KIND_LABELS } from './task-candidates-text';

const REASONS: Readonly<Record<string, string>> = {
  expression_failed: 'a expressão não pôde ser calculada',
  invalid_result: 'a expressão não disse quem é',
  query_failed: 'o diretório do espaço não respondeu',
  unknown_reference: 'não existe no espaço',
  no_member: 'ninguém do espaço serve',
  over_limit: 'passou do limite de 20 pessoas ou grupos',
};

/** O que faltou a um candidato: o lugar dele no desenho, o tipo e o motivo. */
function gapText(gap: unknown): readonly string[] {
  if (!isRecord(gap) || typeof gap.position !== 'number') {
    return [];
  }
  const kind = knownOption({
    value: gap.kind,
    options: DIRECTORY_CANDIDATE_KINDS,
  });
  const label =
    kind === undefined
      ? ''
      : ` (${CANDIDATE_KIND_LABELS[kind].singular.toLowerCase()})`;
  const reason = isFilledText(gap.reason) ? REASONS[gap.reason] : undefined;
  const text = `${gap.position}º${label}`;
  return [reason === undefined ? text : `${text}, ${reason}`];
}

function unresolvedText({ body }: TimelineEntry): string {
  const step = isFilledText(body.stepName)
    ? ` da etapa "${body.stepName}"`
    : '';
  const gaps = Array.isArray(body.gaps) ? body.gaps.flatMap(gapText) : [];
  const text = `Nem todo candidato${step} foi achado`;
  return gaps.length === 0 ? text : `${text}: ${gaps.join('; ')}`;
}

/** O texto do que faltou aos candidatos de uma tarefa que abriu, pelo tipo do fato. */
export const CANDIDATE_GAP_TEXTS: Readonly<
  Record<string, (entry: TimelineEntry) => string>
> = {
  'run.candidates-unresolved.v1': unresolvedText,
};
