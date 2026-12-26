import { stepRefOf } from '@/shared/process/step-marks';
import { isOutOfFlow, kindOf } from '../model/block-specs';
import type { BlockKind, ExpiryPolicy, InnerProcess } from '../model/blocks';
import { parseDocument } from '../model/draft';

/** Uma etapa do desenho, pelo que o painel do diagrama precisa: o endereço, o nome escrito e o tipo do bloco. */
export interface DocumentStep {
  readonly stepRef: string;
  readonly label: string;
  readonly kind: BlockKind;
  /** O que a tarefa humana ou a aprovação faz quando o prazo vence; sem ele, o desenho não escolheu (vale `expired-path`). */
  readonly onExpiry?: ExpiryPolicy;
}

/** WHY: a anotação e o objeto de dados não são etapas, e a exceção é presa a uma; nenhum deles tem estado no diagrama. */
function isStep(kind: BlockKind): boolean {
  return kind !== 'exception' && !isOutOfFlow(kind);
}

interface CollectParams {
  readonly graph: InnerProcess;
  readonly scope?: string;
  readonly steps: DocumentStep[];
}

function collect({ graph, scope, steps }: CollectParams) {
  for (const node of graph.nodes) {
    const kind = kindOf(node);
    if (!isStep(kind)) {
      continue;
    }
    const stepRef = stepRefOf({ scope, id: node.id });
    steps.push({
      stepRef,
      label: node.data.label,
      kind,
      onExpiry: node.data.onExpiry,
    });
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
