import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormInput } from '@coreui/react';
import { useId } from 'react';

import { blockName } from '../model/block-specs';
import { sourceHandleOf } from '../model/connections';
import { type DataUse, dataUseOf } from '../model/data-links';
import type { ProcessIssue } from '../model/issues';
import { findOutputPort, TRANSITION_TEXT } from '../model/ports';
import { closesCycleWithoutLoop } from '../model/undeclared-cycle';
import type { ProcessEdge, ProcessGraph, ProcessNode } from '../process-graph';
import { CycleNote } from './cycle-note';
import { EdgeAnchorFields } from './edge-anchor-fields';
import { IssueList } from './issue-list';
import type { PanelCommands } from './panel-commands';
import { SelectionActions } from './selection-actions';

export interface EdgePropertiesProps {
  readonly edge: ProcessEdge;
  readonly graph: ProcessGraph;
  readonly issues: readonly ProcessIssue[];
  readonly commands: PanelCommands;
}

interface EdgeFieldsProps extends EdgePropertiesProps {
  readonly source: ProcessNode | undefined;
  readonly target: ProcessNode | undefined;
}

interface EdgeAnchorsProps
  extends Pick<EdgePropertiesProps, 'edge' | 'commands'> {
  readonly unanchored: string;
}

function EdgeAnchors({
  edge,
  commands,
  unanchored,
}: Readonly<EdgeAnchorsProps>) {
  return (
    <EdgeAnchorFields
      unanchored={unanchored}
      anchors={edge.data?.anchors}
      onChange={(change) =>
        commands.updateEdgeAnchor({ edgeId: edge.id, ...change })
      }
    />
  );
}

const REMOVED_BLOCK = 'bloco removido';

interface DataEdgeFieldsProps extends EdgeFieldsProps {
  readonly use: DataUse;
}

/** A ligação de dados: quem lê ou grava o quê e onde ela toca os dois. Ela não tem rótulo nem se divide. */
function DataEdgeFields({
  edge,
  source,
  target,
  use,
  commands,
}: Readonly<DataEdgeFieldsProps>) {
  const object = use === 'read' ? source : target;
  const step = use === 'read' ? target : source;
  return (
    <>
      <dl className="small process-edge-facts">
        <dt>Objeto de dados</dt>
        <dd>{object ? blockName(object) : REMOVED_BLOCK}</dd>
        <dt>{use === 'read' ? 'Lido por' : 'Gravado por'}</dt>
        <dd>{step ? blockName(step) : REMOVED_BLOCK}</dd>
      </dl>
      <p className="small text-body-secondary">
        A ligação só documenta o processo: a execução não passa por ela.
      </p>
      <EdgeAnchors
        edge={edge}
        commands={commands}
        unanchored="De frente para a outra ponta"
      />
    </>
  );
}

/** A ligação do fluxo: o significado da transição, o rótulo, onde ela toca os dois blocos e o botão que a divide. */
function FlowEdgeFields({
  edge,
  graph,
  source,
  target,
  commands,
}: Readonly<EdgeFieldsProps>) {
  const labelId = useId();
  const port = source
    ? findOutputPort({ node: source, handle: sourceHandleOf(edge) })
    : undefined;
  const sourceName = source ? blockName(source) : REMOVED_BLOCK;
  const targetName = target ? blockName(target) : REMOVED_BLOCK;
  const isBranch =
    port?.meaning === 'condition' || port?.meaning === 'parallel';

  return (
    <>
      <dl className="small process-edge-facts">
        <dt>Origem</dt>
        <dd>{sourceName}</dd>
        <dt>Destino</dt>
        <dd>{targetName}</dd>
        <dt>Transição</dt>
        <dd>{TRANSITION_TEXT[port?.meaning ?? 'next']}</dd>
      </dl>
      {closesCycleWithoutLoop({ graph, ...edge }) ? <CycleNote /> : null}
      {port?.label ? (
        <p className="small">
          O rótulo &quot;{port.label}&quot; é herdado{' '}
          {isBranch
            ? `do ramo; renomeie o ramo em ${sourceName}.`
            : `da saída de ${sourceName}.`}
        </p>
      ) : (
        <CFormInput
          id={labelId}
          label="Rótulo"
          className="mb-3"
          value={edge.data?.label ?? ''}
          onChange={(event) =>
            commands.updateEdgeLabel({
              edgeId: edge.id,
              label: event.target.value,
            })
          }
        />
      )}
      <EdgeAnchors
        edge={edge}
        commands={commands}
        unanchored="Ponto de ligação do bloco"
      />
      <CButton
        color="secondary"
        variant="outline"
        size="sm"
        className="mb-3"
        onClick={() => commands.requestInsertOnEdge(edge.id)}
      >
        <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
        Inserir bloco na conexão
      </CButton>
    </>
  );
}

/**
 * Propriedades da conexão selecionada: origem, destino, significado da transição, rótulo e onde cada ponta toca o bloco.
 * Quando a saída tem nome (ramo, desfecho da espera, exceção), o rótulo vem dela. A ligação de dados mostra quem lê ou
 * grava o objeto.
 */
export function EdgeProperties(props: Readonly<EdgePropertiesProps>) {
  const { edge, graph, issues, commands } = props;
  const source = graph.nodes.find((node) => node.id === edge.source);
  const target = graph.nodes.find((node) => node.id === edge.target);
  const use = dataUseOf({ source, target });
  const fields = { ...props, source, target };
  return (
    <>
      {use === undefined ? (
        <FlowEdgeFields {...fields} />
      ) : (
        <DataEdgeFields {...fields} use={use} />
      )}
      <IssueList issues={issues} onSelect={commands.focusIssue} />
      <SelectionActions commands={commands} duplication="absent" />
    </>
  );
}
