import type { NodeTypes } from '@xyflow/react';
import type { ComponentProps } from 'react';

import { shapeSizeStyle } from '../nodes/element-shape';
import { nodeTypes } from '../nodes/node-types';
import { RunMarkBadge } from './run-mark-badge';
import { type ProgressUnit, progressText } from './run-marks';
import { useNodeMark, useNodeProgress } from './run-marks-context';

type NodeComponent = NodeTypes[string];

/** O nome do andamento para o leitor de tela, pela unidade que ele conta. */
const PROGRESS_NAME: Readonly<Record<ProgressUnit, string>> = {
  passes: 'Andamento do laço: ',
  items: 'Andamento dos itens: ',
  instances: 'Andamento das instâncias: ',
};

const UNIT_BY_KIND: ReadonlyMap<string, ProgressUnit> = new Map([
  ['for-each', 'items'],
  ['human-task', 'instances'],
  ['approval', 'instances'],
]);

function unitOf(kind: string): ProgressUnit {
  return UNIT_BY_KIND.get(kind) ?? 'passes';
}

/**
 * O bloco do editor, na mesma forma, com o selo da marca da execução, quando a execução já o alcançou, e, no Laço, no
 * "para cada" e na etapa que se repete com andamento em curso, o andamento, na unidade do tipo do bloco. O selo e o
 * andamento ficam fora da borda: em cima e embaixo da atividade, e à esquerda do evento e do desvio, que têm o nome à
 * direita.
 */
function withRunMark(Component: NodeComponent): NodeComponent {
  function MarkedNode(props: ComponentProps<NodeComponent>) {
    const mark = useNodeMark(props.id);
    const progress = useNodeProgress(props.id);
    const unit = unitOf(props.type);
    const style = shapeSizeStyle({ type: props.type, data: props.data });
    return (
      <>
        <Component {...props} />
        {mark === undefined ? null : <RunMarkBadge mark={mark} style={style} />}
        {progress === undefined ? null : (
          <span className="process-run-progress" style={style}>
            <span className="visually-hidden">{PROGRESS_NAME[unit]}</span>
            {progressText({ progress, unit })}
          </span>
        )}
      </>
    );
  }
  return MarkedNode;
}

function markedTypes(types: NodeTypes): NodeTypes {
  const marked: NodeTypes = {};
  for (const [kind, Component] of Object.entries(types)) {
    marked[kind] = withRunMark(Component);
  }
  return marked;
}

// WHY: os tipos saem dos blocos do editor, sem lista própria: um tipo novo de bloco aparece no diagrama sem mexer aqui.
// NOTE: fora de componente de propósito; um objeto novo a cada render faz o React Flow remontar todos os blocos.
export const runNodeTypes: NodeTypes = markedTypes(nodeTypes);
