import { cilExternalLink } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import {
  Handle,
  type NodeProps,
  Position,
  useUpdateNodeInternals,
} from '@xyflow/react';
import { useEffect, useRef } from 'react';

import { useCanvasActions } from '../canvas-actions';
import { useElementIssues } from '../issues-context';
import { blockName, kindOf, specOf } from '../model/block-specs';
import { INPUT_HANDLE } from '../model/blocks';
import {
  inputPortLabel,
  type OutputPort,
  outputPortLabel,
  outputPorts,
  type PortNode,
} from '../model/ports';
import type { ProcessNode } from '../process-graph';
import { BlockBody } from './block-body';
import { BorderZones } from './border-zones';
import { blockClassName, IssueMarker } from './issue-marker';
import { nodeDetail } from './node-details';

export interface PortsProps {
  readonly node: PortNode;
  readonly ports: readonly OutputPort[];
}

/**
 * Saídas com nome (ramos, desfechos da espera, pareceres da aprovação, prazo expirado), distribuídas na base do bloco,
 * cada uma sob o próprio nome; a saída normal da tarefa humana com prazo não tem nome.
 */
export function NamedOutputs({ node, ports }: Readonly<PortsProps>) {
  return (
    <div className="process-branches">
      {ports.map((port, index) => (
        <span key={port.id} className="process-branch">
          {port.label}
          <Handle
            type="source"
            position={Position.Bottom}
            id={port.id}
            style={{ left: `${((index + 0.5) / ports.length) * 100}%` }}
            aria-label={outputPortLabel({ node, port })}
          />
        </span>
      ))}
    </div>
  );
}

export interface BlockPortsProps {
  readonly id: string;
  readonly node: PortNode;
}

/**
 * Pontos de entrada e saída do bloco conforme o tipo; o React Flow é avisado quando as saídas mudam. O tipo de saída
 * única que ganha a saída "Prazo expirado" passa a mostrar as saídas com nome. Durante o arraste de uma conexão, a borda
 * inteira aceita a ponta.
 *
 * WHY: na montagem quem mede é o próprio React Flow, todos os blocos juntos; avisar aqui, bloco a bloco, o faria
 * enquadrar o canvas só com o primeiro medido.
 *
 * NOTE: as faixas da borda vêm depois dos pontos porque repetem o id deles, e o React Flow usa o primeiro que acha.
 */
export function BlockPorts({ id, node }: Readonly<BlockPortsProps>) {
  const spec = specOf(kindOf(node));
  const ports = outputPorts(node);
  const portIds = ports.map((port) => port.id).join(' ');
  const updateNodeInternals = useUpdateNodeInternals();
  const [single] = ports;
  const isSingle =
    spec.output === 'single' && single !== undefined && ports.length === 1;

  const measuredPorts = useRef(portIds);

  useEffect(() => {
    if (measuredPorts.current === portIds) {
      return;
    }
    measuredPorts.current = portIds;
    updateNodeInternals(id);
  }, [id, portIds, updateNodeInternals]);

  return (
    <>
      {spec.input === 'none' ? null : (
        <Handle
          type="target"
          position={Position.Top}
          id={INPUT_HANDLE}
          aria-label={inputPortLabel(node)}
        />
      )}
      {isSingle ? (
        <Handle
          type="source"
          position={Position.Bottom}
          id={single.id}
          aria-label={outputPortLabel({ node, port: single })}
        />
      ) : null}
      {!isSingle && ports.length > 0 ? (
        <NamedOutputs node={node} ports={ports} />
      ) : null}
      <BorderZones id={id} node={node} />
    </>
  );
}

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

/** Atividades e subprocesso: símbolo, cor e nome do tipo, o detalhe principal e as saídas que o tipo tem. */
export function BlockNode({ id, type, data }: NodeProps<ProcessNode>) {
  const kind = kindOf({ type });
  const issues = useElementIssues(id);
  const { openSubprocess } = useCanvasActions();
  const node: PortNode = { type: kind, data };
  const name = blockName(node);
  const detail = nodeDetail(node);

  return (
    <div className={blockClassName({ kind, issues })}>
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
      <IssueMarker issues={issues} />
      <BlockPorts id={id} node={node} />
    </div>
  );
}
