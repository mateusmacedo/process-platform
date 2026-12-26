import { isDataKey } from '@/shared/process/data-keys';

import type { InnerProcess } from './blocks';
import { INPUT_ROOT } from './expression-roots';

/** Uma leitura de `entrada.<chave>`; `etapas.entrada.<chave>` lê um bloco com esse nome e fica de fora. */
const INPUT_REFERENCE = new RegExp(
  String.raw`(?<![\w.])${INPUT_ROOT}\.([a-z][a-z0-9_]*)`,
  'g',
);

/** O que não é expressão do nível: o título escrito pela pessoa e o desenho de dentro, que lê as entradas do dono. */
const OUTSIDE_KEYS: ReadonlySet<string> = new Set(['label', 'process']);

/** Os textos de um valor do documento, em qualquer profundidade. */
function textsOf(value: unknown): readonly string[] {
  if (typeof value === 'string') {
    return [value];
  }
  if (typeof value !== 'object' || value === null) {
    return [];
  }
  return Object.entries(value)
    .filter(([key]) => !OUTSIDE_KEYS.has(key))
    .flatMap(([, inner]) => textsOf(inner));
}

/** As entradas que os blocos deste nível leem, sem repetir, na ordem do desenho. */
export function readInputs({
  nodes,
}: Readonly<Pick<InnerProcess, 'nodes'>>): readonly string[] {
  const keys = nodes
    .flatMap((node) => textsOf(node.data))
    .flatMap((text) => [...text.matchAll(INPUT_REFERENCE)])
    .map(([, key]) => key)
    .filter(isDataKey);
  return [...new Set(keys)];
}
