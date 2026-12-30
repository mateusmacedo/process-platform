import { fireEvent, render, screen } from '@testing-library/react';
import { useRef, useState } from 'react';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import type { ConnectionData } from '@/shared/api/connection-contract';
import type { ContractReader } from '@/shared/api/contract-reading-contract';

import { ActivityChoicesProvider } from '../activity-choices-context';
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
  readonly contractReader?: ContractReader;
  readonly connections?: readonly ConnectionData[];
}

/** O que a tela gravou nas definições até agora. */
export interface SeenDeclarations {
  current: Declarations;
  /** O desenho como a tela o deixou. */
  graph?: Graph;
}

interface HarnessProps extends DefinitionsHarnessParams {
  readonly seen: SeenDeclarations;
}

const EMPTY_GRAPH: Graph = { nodes: [], edges: [] };

function Harness({
  initial,
  graph: initialGraph = EMPTY_GRAPH,
  contractReader,
  connections = [],
  onPin = () => {},
  issues = [],
  readOnly = false,
  seen,
}: Readonly<HarnessProps>) {
  const [declarations, setDeclarations] = useState(initial);
  const [graph, setGraph] = useState(initialGraph);
  const created = useRef(0);
  seen.current = declarations;
  seen.graph = graph;
  return (
    <ActivityChoicesProvider
      value={{
        activities: { kind: 'ready', value: [] },
        connections: { kind: 'ready', value: connections },
      }}
    >
      <DefinitionsDialog
        contractReader={contractReader}
        declarations={declarations}
        graph={graph}
        issues={issues}
        readOnly={readOnly}
        onClose={() => {}}
        editor={{
          changeDeclarations: ({ update, updateGraph }: DeclarationChange) => {
            setDeclarations(update);
            if (updateGraph) {
              setGraph(updateGraph);
            }
          },
          createId: () => `novo-${++created.current}`,
          pinDataKeys: onPin,
          canUndo: false,
          canRedo: false,
          undo: () => {},
          redo: () => {},
        }}
      />
    </ActivityChoicesProvider>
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
  render(
    <SwitchGuardProvider>
      <Harness {...params} seen={seen} />
    </SwitchGuardProvider>,
  );
  fireEvent.click(screen.getByRole('tab', { name: tab }));
  return seen;
}
