import { fireEvent, render, screen } from '@testing-library/react';
import { useRef, useState } from 'react';

import type { DeclarationChange } from '../declaration-commands';
import type { Graph } from '../model/blocks';
import type { Declarations } from '../model/declarations';
import type { ProcessIssue } from '../model/issues';
import type { DataPick } from '../model/pinned-keys';
import { DefinitionsDialog } from './definitions-dialog';

export interface DefinitionsHarnessParams {
  readonly initial: Declarations;
  /** O desenho principal; sem ele, um desenho vazio. */
  readonly graph?: Graph;
  readonly onPin?: (pick: DataPick) => void;
  readonly issues?: readonly ProcessIssue[];
  readonly readOnly?: boolean;
}

/** O que a tela gravou nas definições até agora. */
export interface SeenDeclarations {
  current: Declarations;
}

interface HarnessProps extends DefinitionsHarnessParams {
  readonly seen: SeenDeclarations;
}

const EMPTY_GRAPH: Graph = { nodes: [], edges: [] };

function Harness({
  initial,
  graph = EMPTY_GRAPH,
  onPin = () => {},
  issues = [],
  readOnly = false,
  seen,
}: Readonly<HarnessProps>) {
  const [declarations, setDeclarations] = useState(initial);
  const created = useRef(0);
  seen.current = declarations;
  return (
    <DefinitionsDialog
      declarations={declarations}
      graph={graph}
      issues={issues}
      readOnly={readOnly}
      onClose={() => {}}
      editor={{
        changeDeclarations: ({ update }: DeclarationChange) =>
          setDeclarations(update),
        createId: () => `novo-${++created.current}`,
        pinDataKeys: onPin,
        canUndo: false,
        canRedo: false,
        undo: () => {},
        redo: () => {},
      }}
    />
  );
}

export interface OpenTabParams extends DefinitionsHarnessParams {
  readonly tab: string;
}

/** Abre as definições na aba pedida, com o que a tela gravar à mão do teste. */
export function openDefinitionsTab({
  tab,
  ...params
}: OpenTabParams): SeenDeclarations {
  const seen: SeenDeclarations = { current: params.initial };
  render(<Harness {...params} seen={seen} />);
  fireEvent.click(screen.getByRole('tab', { name: tab }));
  return seen;
}
