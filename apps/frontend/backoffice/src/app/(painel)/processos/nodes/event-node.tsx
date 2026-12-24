import type { NodeProps } from '@xyflow/react';
import type { CSSProperties } from 'react';

import { BlockSymbol } from '../block-symbol';
import { useDeclarations } from '../declarations-context';
import { useElementIssues } from '../issues-context';
import { nodeNotation } from '../model/block-notation';
import { blockName, kindOf, specOf } from '../model/block-specs';
import { exceptionTriggerText } from '../model/exceptions';
import type { PortNode } from '../model/ports';
import type { ProcessNode } from '../process-graph';
import { BlockBody } from './block-body';
import { BlockPorts } from './block-node';
import { useExceptionLink } from './exception-links-context';
import { blockClassName, IssueMarker } from './issue-marker';
import { nodeDetail } from './node-details';

/**
 * Início, Fim, os eventos intermediários (Aguardar evento, Lançar evento e Temporizador) e o Evento de exceção. A exceção é um círculo
 * pequeno preso à borda da tarefa: traço contínuo quando interrompe a atividade, tracejado quando abre um caminho a mais
 * sem interromper. Ao lado do círculo vão o nome dela e o gatilho, e as exceções da mesma etapa empilham os rótulos em
 * vez de cobri-los.
 *
 * NOTE: a posição do rótulo sai do CSS, que só precisa saber em que lugar da fila a exceção está.
 */
export function EventNode({ id, type, data }: NodeProps<ProcessNode>) {
  const kind = kindOf({ type });
  const spec = specOf(kind);
  const issues = useElementIssues(id);
  const link = useExceptionLink(id);
  const declarations = useDeclarations();
  const node: PortNode = { type: kind, data };
  const name = blockName(node);

  if (kind === 'exception') {
    const mode =
      data.interrupting === false ? 'non-interrupting' : 'interrupting';
    const slot = { '--exception-slot': link?.slot ?? 0 } as CSSProperties;
    return (
      <div
        className={`${blockClassName({ kind, issues })} process-exception process-exception--${mode}`}
        title={link ? `${name}, presa a ${link.ownerName}` : name}
      >
        <BlockSymbol notation={nodeNotation(node, declarations)} />
        <span className="process-exception__caption" style={slot}>
          <span className="visually-hidden">{`${spec.label}: `}</span>
          <strong>{name}</strong>
          <span>{exceptionTriggerText({ data, declarations })}</span>
        </span>
        <IssueMarker issues={issues} />
        <BlockPorts id={id} node={node} />
      </div>
    );
  }

  const detail = nodeDetail({ ...node, declarations });
  return (
    <div className={`${blockClassName({ kind, issues })} process-event`}>
      <BlockBody node={node} declarations={declarations}>
        {detail ? (
          <span className="process-block__description">{detail}</span>
        ) : null}
      </BlockBody>
      <IssueMarker issues={issues} />
      <BlockPorts id={id} node={node} />
    </div>
  );
}
