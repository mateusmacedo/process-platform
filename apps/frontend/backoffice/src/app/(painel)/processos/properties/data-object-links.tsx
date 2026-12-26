import { cilX } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import { blockName } from '../model/block-specs';
import { linkableSteps, linkedSteps } from '../model/data-link-edits';
import type { DataUse } from '../model/data-links';
import type { ProcessGraph, ProcessNode } from '../process-graph';
import type { PanelCommands } from './panel-commands';

interface UseText {
  readonly title: string;
  readonly empty: string;
  readonly add: string;
}

const USE_TEXT: Readonly<Record<DataUse, UseText>> = {
  read: {
    title: 'Etapas que leem',
    empty: 'Nenhuma etapa lê este dado.',
    add: 'Adicionar etapa que lê',
  },
  write: {
    title: 'Etapas que gravam',
    empty: 'Nenhuma etapa grava este dado.',
    add: 'Adicionar etapa que grava',
  },
};

/** O que as listas de etapas pedem ao editor. */
export type DataLinkCommands = Pick<PanelCommands, 'linkData' | 'unlinkData'>;

export interface DataObjectLinksProps {
  readonly node: ProcessNode;
  readonly graph: ProcessGraph;
  readonly commands: DataLinkCommands;
}

interface LinkedStepsProps extends DataObjectLinksProps {
  readonly use: DataUse;
}

function LinkedSteps({
  node,
  graph,
  commands,
  use,
}: Readonly<LinkedStepsProps>) {
  const selectId = useId();
  const text = USE_TEXT[use];
  const params = { graph, objectId: node.id, use };
  const linked = linkedSteps(params);
  const linkable = linkableSteps(params);
  return (
    <fieldset className="mb-3">
      <legend className="fs-6 fw-semibold">{text.title}</legend>
      {linked.length === 0 ? (
        <p className="small text-body-secondary mb-2">{text.empty}</p>
      ) : (
        <ul className="list-unstyled small mb-2">
          {linked.map(({ edgeId, name }) => (
            <li key={edgeId} className="d-flex align-items-center gap-2">
              <span className="flex-grow-1">{name}</span>
              <CButton
                color="secondary"
                variant="ghost"
                size="sm"
                aria-label={`Desligar ${name}`}
                onClick={() => commands.unlinkData(edgeId)}
              >
                <CIcon icon={cilX} aria-hidden="true" />
              </CButton>
            </li>
          ))}
        </ul>
      )}
      {linkable.length > 0 ? (
        <CFormSelect
          id={selectId}
          size="sm"
          aria-label={text.add}
          value=""
          onChange={(event) =>
            commands.linkData({
              objectId: node.id,
              stepId: event.target.value,
              use,
            })
          }
        >
          <option value="" disabled>
            {text.add}
          </option>
          {linkable.map((step) => (
            <option key={step.id} value={step.id}>
              {blockName(step)}
            </option>
          ))}
        </CFormSelect>
      ) : null}
    </fieldset>
  );
}

/**
 * Quem lê e quem grava o objeto de dados, com a etapa a ligar e o botão que a desliga: o caminho de quem não arrasta a
 * linha pelo canvas.
 */
export function DataObjectLinks(props: Readonly<DataObjectLinksProps>) {
  return (
    <>
      <LinkedSteps {...props} use="write" />
      <LinkedSteps {...props} use="read" />
    </>
  );
}
