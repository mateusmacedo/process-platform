import { cilExternalLink } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import type { NodeProps } from '@xyflow/react';

import { useCanvasActions } from '../canvas-actions';
import { blockName, kindOf } from '../model/block-specs';
import type { PortNode } from '../model/ports';
import type { ProcessNode } from '../process-graph';
import { BlockBody } from './block-body';
import { ActivityShape } from './element-shape';
import { nodeDetail } from './node-details';

interface SubprocessSummaryProps {
  readonly data: ProcessNode['data'];
}

/** Representação externa do subprocesso: o que ele recebe e o que devolve, além do objetivo. */
function SubprocessSummary({ data }: Readonly<SubprocessSummaryProps>) {
  const inputs = data.inputs?.trim();
  const outputs = data.outputs?.trim();
  if (!inputs && !outputs) {
    return null;
  }
  return (
    <dl className="process-block__io">
      {inputs ? (
        <>
          <dt>Entradas</dt>
          <dd>{inputs}</dd>
        </>
      ) : null}
      {outputs ? (
        <>
          <dt>Saídas</dt>
          <dd>{outputs}</dd>
        </>
      ) : null}
    </dl>
  );
}

/** Atividades e subprocesso: a forma da atividade com o nome do tipo, o nome do bloco e o detalhe principal dentro. */
export function BlockNode({ id, type, data }: NodeProps<ProcessNode>) {
  const kind = kindOf({ type });
  const { openSubprocess } = useCanvasActions();
  const node: PortNode = { type: kind, data };
  const name = blockName(node);
  const detail = nodeDetail(node);

  return (
    <ActivityShape id={id} node={node}>
      <BlockBody node={node}>
        {detail ? (
          <span className="process-block__description">{detail}</span>
        ) : null}
        {kind === 'subprocess' ? <SubprocessSummary data={data} /> : null}
        {kind === 'subprocess' ? (
          <button
            type="button"
            className="btn btn-link btn-sm p-0 nodrag process-block__open"
            onClick={() => openSubprocess(id)}
          >
            <CIcon icon={cilExternalLink} aria-hidden="true" className="me-1" />
            Abrir {name}
          </button>
        ) : null}
      </BlockBody>
    </ActivityShape>
  );
}
