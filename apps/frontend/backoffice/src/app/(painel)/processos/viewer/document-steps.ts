import { type StepRef, stepRefOf } from '@/shared/process/step-marks';

import { type BlockKind, type InnerProcess, kindOf } from '../model/blocks';
import { parseDocument } from '../model/draft';

/** Uma etapa do desenho, pelo que o painel do diagrama precisa: o endereço, o nome escrito e o tipo do bloco. */
export interface DocumentStep {
  readonly stepRef: StepRef;
  readonly label: string;
  readonly kind: BlockKind;
}

/** WHY: anotação não é etapa, e a exceção é presa a uma etapa; nenhuma das duas tem estado no diagrama. */
const NOT_STEPS: ReadonlySet<BlockKind> = new Set(['annotation', 'exception']);

interface CollectParams {
  readonly graph: InnerProcess;
  readonly scope?: StepRef;
  readonly steps: DocumentStep[];
}

function collect({ graph, scope, steps }: CollectParams) {
  for (const node of graph.nodes) {
    const kind = kindOf(node);
    if (NOT_STEPS.has(kind)) {
      continue;
    }
    const stepRef = stepRefOf({ scope, id: node.id });
    steps.push({ stepRef, label: node.data.label, kind });
    const inner = node.data.process;
    if (kind === 'subprocess' && inner !== undefined) {
      collect({ graph: inner, scope: stepRef, steps });
    }
  }
}

/**
 * As etapas do desenho publicado, inclusive as de dentro dos subprocessos desenhados no próprio bloco, na ordem do
 * desenho; `[]` quando o texto não é um desenho legível. É leitura do desenho para a tela, e não o roteiro de uma
 * execução.
 */
export function documentSteps(documentText: string): readonly DocumentStep[] {
  const reading = parseDocument(documentText);
  if (reading === null) {
    return [];
  }
  const steps: DocumentStep[] = [];
  collect({ graph: reading.document.graph, steps });
  return steps;
}
