import { REPETITION_ROOT } from './expression-roots';
import type { RepetitionSourceKind } from './repetition';

/** Um nome que uma expressão pode ler, com o que ele quer dizer. */
export interface NamedReference {
  readonly reference: string;
  readonly meaning: string;
}

function reference(key: string, meaning: string): NamedReference {
  return { reference: `${REPETITION_ROOT}.${key}`, meaning };
}

const ITEM = reference('item', 'o item da lista de que a instância trata');

const COUNTS: readonly NamedReference[] = [
  reference('numero', 'o número da instância, a partir de 1'),
  reference('total', 'quantas instâncias a etapa tem'),
  reference('criadas', 'quantas já abriram, até agora'),
  reference('ativas', 'quantas estão abertas'),
  reference('concluidas', 'quantas já foram respondidas'),
  reference('terminadas', 'quantas foram encerradas sem resposta'),
];

/** O que cada instância da etapa que se repete oferece às expressões dela; o item só existe na repetição por lista. */
export function instanceData(
  source: RepetitionSourceKind,
): readonly NamedReference[] {
  return source === 'list' ? [ITEM, ...COUNTS] : COUNTS;
}
