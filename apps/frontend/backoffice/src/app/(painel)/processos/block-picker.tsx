import {
  CButton,
  CModal,
  CModalBody,
  CModalFooter,
  CModalHeader,
  CModalTitle,
} from '@coreui/react';
import { useId, useState } from 'react';

import { useBlockCatalog } from './block-catalog-context';
import { BlockCatalogEntry } from './block-catalog-entry';
import { BlockCatalogSearch } from './block-catalog-search';
import { ProblemFlowLegend } from './edges/edge-problem';
import { DataLinkLegend, DefaultFlowLegend } from './edges/sequence-flow-marks';
import { searchBlockSpecs } from './model/block-search';
import { BLOCK_CATEGORIES, BLOCK_SPECS } from './model/block-specs';
import type { BlockSpec, Graph } from './model/blocks';
import { type BlockPlace, fitsPlace } from './model/event-gateway';
import {
  choiceOf,
  type LibraryChoice,
  type LibraryEntry,
  libraryEntries,
} from './model/library-blocks';

/** De onde veio o pedido: o + de uma conexão ou uma ligação solta numa área vazia. */
export type PickerRequest =
  | { readonly purpose: 'edge'; readonly edgeId: string }
  | {
      readonly purpose: 'output';
      readonly source: string;
      readonly sourceHandle: string | null;
      readonly position: { readonly x: number; readonly y: number };
    };

/** Tipos que cabem no pedido: todos recebem entrada; no meio de uma conexão, também precisam ter saída. */
export function compatibleSpecs(
  request: PickerRequest,
  specs: readonly BlockSpec[] = BLOCK_SPECS,
): BlockSpec[] {
  return specs.filter((spec) => {
    const acceptsInput = spec.input !== 'none';
    const continues = spec.output !== 'none';
    return request.purpose === 'edge'
      ? acceptsInput && continues
      : acceptsInput;
  });
}

export interface LinkableSpecsParams {
  readonly request: PickerRequest;
  readonly specs: readonly BlockSpec[];
  readonly graph: Graph;
}

function placeOf(request: PickerRequest, graph: Graph): BlockPlace {
  if (request.purpose === 'output') {
    return { sourceId: request.source };
  }
  const edge = graph.edges.find(({ id }) => id === request.edgeId);
  return { sourceId: edge?.source, targetId: edge?.target };
}

/** Dos tipos que cabem no pedido, os que a ligação dele aceita: a Decisão por evento só leva a quem espera um evento. */
export function linkableSpecs({
  request,
  specs,
  graph,
}: LinkableSpecsParams): BlockSpec[] {
  const place = placeOf(request, graph);
  return compatibleSpecs(request, specs).filter(({ kind }) =>
    fitsPlace({ ...place, graph, kind }),
  );
}

interface PickerOptionProps {
  readonly spec: LibraryEntry;
  readonly onPick: (choice: LibraryChoice) => void;
}

/** A legenda em BPMN fica na descrição, para o nome do botão seguir sendo o nome e a dica do bloco. */
function PickerOption({ spec, onPick }: Readonly<PickerOptionProps>) {
  const id = useId();
  const ids = {
    label: `${id}label`,
    hint: `${id}hint`,
    caption: `${id}caption`,
  };
  return (
    <CButton
      color="secondary"
      variant="outline"
      className={`d-flex align-items-center gap-2 text-start process-palette-item--${spec.kind} process-picker-item`}
      aria-labelledby={`${ids.label} ${ids.hint}`}
      aria-describedby={ids.caption}
      onClick={() => onPick(choiceOf(spec))}
    >
      <BlockCatalogEntry spec={spec} ids={ids} />
    </CButton>
  );
}

interface PickerGroupsProps {
  readonly specs: readonly LibraryEntry[];
  readonly onPick: (choice: LibraryChoice) => void;
}

function PickerGroups({ specs, onPick }: Readonly<PickerGroupsProps>) {
  return BLOCK_CATEGORIES.map(({ category, label }) => {
    const inCategory = specs.filter((spec) => spec.category === category);
    if (inCategory.length === 0) {
      return null;
    }
    return (
      <section key={category} aria-label={label} className="mb-3">
        <h3 className="h6">{label}</h3>
        <div className="d-grid gap-2">
          {inCategory.map((spec) => (
            <PickerOption key={choiceOf(spec)} spec={spec} onPick={onPick} />
          ))}
        </div>
      </section>
    );
  });
}

/** O que os sinais de uma conexão do canvas querem dizer: a barra do começo, a linha pontilhada e a etiqueta do problema. */
function FlowLegend() {
  return (
    <ul
      aria-label="Legenda das conexões"
      className="list-unstyled small text-body-secondary mb-0"
    >
      <li className="d-flex flex-wrap align-items-center gap-2">
        <DefaultFlowLegend />
      </li>
      <li className="d-flex flex-wrap align-items-center gap-2 mt-1">
        <DataLinkLegend />
      </li>
      <li className="d-flex flex-wrap align-items-center gap-2 mt-1">
        <ProblemFlowLegend />
      </li>
    </ul>
  );
}

interface PickerSearch {
  readonly request: PickerRequest | null;
  readonly query: string;
}

interface PickerCatalogProps {
  readonly graph: Graph;
  readonly request: PickerRequest | null;
  readonly specs: readonly BlockSpec[];
  readonly onPick: (choice: LibraryChoice) => void;
}

/**
 * A busca, os grupos dos tipos que cabem no pedido e a legenda das conexões.
 *
 * NOTE: o texto digitado vale só para o pedido em que foi digitado, e o diálogo aberto de novo começa sem busca.
 */
function PickerCatalog({
  request,
  specs,
  graph,
  onPick,
}: Readonly<PickerCatalogProps>) {
  const [search, setSearch] = useState<PickerSearch>({
    request: null,
    query: '',
  });
  const query = search.request === request ? search.query : '';
  const compatible =
    request === null ? [] : linkableSpecs({ request, specs, graph });
  const matches = searchBlockSpecs({
    specs: libraryEntries(compatible),
    query,
  });
  return (
    <>
      <BlockCatalogSearch
        query={query}
        matchCount={matches.length}
        onChange={(text) => setSearch({ request, query: text })}
      />
      <PickerGroups specs={matches} onPick={onPick} />
      <FlowLegend />
    </>
  );
}

export interface BlockPickerProps {
  /** O canvas aberto, de onde saem os blocos vizinhos do pedido. */
  readonly graph: Graph;
  readonly request: PickerRequest | null;
  readonly onPick: (choice: LibraryChoice) => void;
  readonly onCancel: () => void;
}

/** A biblioteca filtrada pelos tipos compatíveis, num diálogo: escolher cria e liga o bloco numa ação só. */
export function BlockPicker({
  graph,
  request,
  onPick,
  onCancel,
}: Readonly<BlockPickerProps>) {
  const titleId = useId();
  const catalog = useBlockCatalog();
  const title =
    request?.purpose === 'edge'
      ? 'Inserir bloco na conexão'
      : 'Criar bloco ligado à saída';
  return (
    <CModal
      visible={request !== null}
      onClose={onCancel}
      aria-labelledby={titleId}
      scrollable
    >
      <CModalHeader>
        <CModalTitle id={titleId}>{title}</CModalTitle>
      </CModalHeader>
      <CModalBody>
        {catalog.kind === 'loading' ? (
          <output className="d-block small text-body-secondary">
            Carregando os blocos…
          </output>
        ) : null}
        {catalog.kind === 'failed' ? (
          <p role="alert" className="small mb-0">
            {`Não foi possível carregar os blocos. ${catalog.message}`}
          </p>
        ) : null}
        {catalog.kind === 'ready' ? (
          <PickerCatalog
            request={request}
            specs={catalog.specs}
            graph={graph}
            onPick={onPick}
          />
        ) : null}
      </CModalBody>
      <CModalFooter>
        <CButton color="secondary" onClick={onCancel}>
          Cancelar
        </CButton>
      </CModalFooter>
    </CModal>
  );
}
