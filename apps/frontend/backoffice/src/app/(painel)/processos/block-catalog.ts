import type { NodeType } from '@/shared/api/process-contract';
import { BLOCK_SPECS } from './model/block-specs';
import type { BlockSpec, InputLimit, OutputMode } from './model/blocks';

/** Os blocos que a biblioteca oferece: lidos do serviço, com a leitura em andamento ou falha. */
export type BlockCatalog =
  | { readonly kind: 'loading' }
  | {
      readonly kind: 'failed';
      readonly message: string;
      readonly retry: () => void;
    }
  | { readonly kind: 'ready'; readonly specs: readonly BlockSpec[] };

/** Os blocos como o painel os conhece, para o editor montado sem o serviço (nos testes de componente). */
export const LOCAL_BLOCK_CATALOG: BlockCatalog = {
  kind: 'ready',
  specs: BLOCK_SPECS,
};

const OUTPUT_MODES: readonly OutputMode[] = [
  'none',
  'single',
  'branches',
  'events',
  'verdicts',
  'passes',
];

function inputOf(limit: number | null): InputLimit {
  if (limit === 0) {
    return 'none';
  }
  return limit === 1 ? 'one' : 'many';
}

function outputOf(mode: string, fallback: OutputMode): OutputMode {
  return OUTPUT_MODES.find((known) => known === mode) ?? fallback;
}

/**
 * Os blocos que a biblioteca oferece: os tipos do serviço que o painel sabe desenhar, na ordem da biblioteca, com
 * rótulo, dica e categoria do painel e os limites de entrada e o modo de saída do serviço. Tipo que o serviço não tem
 * não é oferecido, e tipo que o painel não conhece não tem como ser mostrado.
 */
export function specsOfNodeTypes(types: readonly NodeType[]): BlockSpec[] {
  const byKind = new Map(types.map((type) => [type.kind, type]));
  const specs: BlockSpec[] = [];
  for (const spec of BLOCK_SPECS) {
    const type = byKind.get(spec.kind);
    if (type !== undefined) {
      specs.push({
        ...spec,
        input: inputOf(type.inputLimit),
        output: outputOf(type.outputMode, spec.output),
      });
    }
  }
  return specs;
}
