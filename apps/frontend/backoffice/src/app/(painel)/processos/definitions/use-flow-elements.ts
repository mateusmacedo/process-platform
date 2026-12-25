import { useCallback, useEffect, useMemo, useRef, useState } from 'react';

import type { NodeType } from '@/shared/api/process-contract';
import type { PagedList } from '@/shared/hooks/use-paged-list';

import {
  type CallableVersionReading,
  useCallableProcesses,
} from '../callable-processes';
import type { CalledProcess, Graph } from '../model/blocks';
import {
  type Collaboration,
  isOwnProcess,
  type Participant,
} from '../model/collaboration';
import { parseDocument } from '../model/draft';
import {
  elementsOf,
  type FlowElement,
  type MessageFlowSides,
  sidesOfNodeTypes,
} from '../model/message-flow-rules';

interface ElementsFailed {
  readonly kind: 'failed';
  readonly message: string;
  readonly retry: () => void;
}

interface ElementsReady {
  readonly kind: 'ready';
  readonly elements: readonly FlowElement[];
}

/** Os elementos do processo de um participante; `none` quando ele não tem processo e só a borda se liga. */
export type ElementsReading =
  | { readonly kind: 'none' }
  | { readonly kind: 'loading' }
  | ElementsFailed
  | ElementsReady;

const NO_ELEMENTS: ElementsReading = { kind: 'none' };
const LOADING: ElementsReading = { kind: 'loading' };
const UNREADABLE = 'Não foi possível ler essa versão do processo.';

type VersionReading = Omit<ElementsFailed, 'retry'> | ElementsReady;

function versionKey({ definitionId, version }: CalledProcess): string {
  return `${definitionId}:${version}`;
}

function versionReading(reading: CallableVersionReading): VersionReading {
  if (reading.kind === 'failed') {
    return reading;
  }
  const parsed = parseDocument(reading.documentText);
  return parsed === null
    ? { kind: 'failed', message: UNREADABLE }
    : { kind: 'ready', elements: elementsOf(parsed.document.graph) };
}

/**
 * Os elementos das versões publicadas que os participantes usam, cada versão lida uma vez.
 *
 * NOTE: `requested` guarda o que já foi pedido, para mudar o nome de um participante não ler tudo de novo.
 */
function usePublishedElements(collaboration: Collaboration | undefined) {
  const { readVersion } = useCallableProcesses();
  const [readings, setReadings] = useState<ReadonlyMap<string, VersionReading>>(
    new Map(),
  );
  const requested = useRef(new Set<string>());

  const read = useCallback(
    (process: CalledProcess) => {
      const key = versionKey(process);
      requested.current.add(key);
      void readVersion(process).then((reading) =>
        setReadings((current) =>
          new Map(current).set(key, versionReading(reading)),
        ),
      );
    },
    [readVersion],
  );

  useEffect(() => {
    for (const { processRef } of collaboration?.participants ?? []) {
      const published = processRef !== undefined && !isOwnProcess(processRef);
      if (published && !requested.current.has(versionKey(processRef))) {
        read(processRef);
      }
    }
  }, [collaboration, read]);

  function retry(process: CalledProcess) {
    setReadings((current) => {
      const next = new Map(current);
      next.delete(versionKey(process));
      return next;
    });
    read(process);
  }

  return (process: CalledProcess): ElementsReading => {
    const reading = readings.get(versionKey(process));
    if (reading === undefined) {
      return LOADING;
    }
    return reading.kind === 'failed'
      ? { ...reading, retry: () => retry(process) }
      : reading;
  };
}

export interface UseFlowElementsParams {
  /** O desenho principal, de onde saem os elementos do próprio processo. */
  readonly graph: Graph;
  readonly collaboration: Collaboration | undefined;
  readonly nodeTypes: PagedList<NodeType>;
}

/** O que as pontas dos fluxos podem escolher em cada participante, e de que lado cada tipo de elemento fica. */
export interface FlowElements {
  readonly sides: MessageFlowSides;
  readonly elementsOf: (
    participant: Participant | undefined,
  ) => ElementsReading;
}

export function useFlowElements({
  graph,
  collaboration,
  nodeTypes,
}: UseFlowElementsParams): FlowElements {
  const { phase, items, retry } = nodeTypes;
  const sides = useMemo(() => sidesOfNodeTypes(items), [items]);
  const own = useMemo(() => elementsOf(graph), [graph]);
  const publishedElements = usePublishedElements(collaboration);

  function elementsOfParticipant(
    participant: Participant | undefined,
  ): ElementsReading {
    const processRef = participant?.processRef;
    if (processRef === undefined) {
      return NO_ELEMENTS;
    }
    if (phase.kind === 'loading') {
      return LOADING;
    }
    if (phase.kind === 'failed') {
      return { ...phase, retry };
    }
    return isOwnProcess(processRef)
      ? { kind: 'ready', elements: own }
      : publishedElements(processRef);
  }

  return { sides, elementsOf: elementsOfParticipant };
}
