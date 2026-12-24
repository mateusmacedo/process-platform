import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { type DragEvent, useId, useState } from 'react';

import type { BlockCatalog } from './block-catalog';
import { useBlockCatalog } from './block-catalog-context';
import { BlockCatalogEntry } from './block-catalog-entry';
import { BlockCatalogSearch } from './block-catalog-search';
import { searchBlockSpecs } from './model/block-search';
import { BLOCK_CATEGORIES } from './model/block-specs';
import type { BlockKind, BlockSpec } from './model/blocks';

/** Tipo do dado no arraste da biblioteca para o canvas; o valor é o tipo do bloco. */
export const BLOCK_DRAG_TYPE = 'application/x-process-block';

interface StartBlockDragParams {
  readonly event: DragEvent<HTMLElement>;
  readonly kind: BlockKind;
}

function startBlockDrag({ event, kind }: Readonly<StartBlockDragParams>) {
  event.dataTransfer.setData(BLOCK_DRAG_TYPE, kind);
  event.dataTransfer.effectAllowed = 'copy';
}

export interface BlockPaletteProps {
  readonly onAdd: (kind: BlockKind) => void;
}

interface PaletteItemProps {
  readonly spec: BlockSpec;
  readonly onAdd: (kind: BlockKind) => void;
}

function PaletteItem({ spec, onAdd }: Readonly<PaletteItemProps>) {
  return (
    <li
      className={`process-palette-item process-palette-item--${spec.kind}`}
      draggable
      onDragStart={(event) => startBlockDrag({ event, kind: spec.kind })}
    >
      <BlockCatalogEntry spec={spec} />
      <button
        type="button"
        className="btn btn-sm btn-ghost-primary"
        aria-label={`Inserir ${spec.label}`}
        onClick={() => onAdd(spec.kind)}
      >
        <CIcon icon={cilPlus} aria-hidden="true" />
      </button>
    </li>
  );
}

interface PaletteGroupsProps {
  readonly specs: readonly BlockSpec[];
  readonly onAdd: (kind: BlockKind) => void;
}

function PaletteGroups({ specs, onAdd }: Readonly<PaletteGroupsProps>) {
  return BLOCK_CATEGORIES.map(({ category, label }) => {
    const inCategory = specs.filter((spec) => spec.category === category);
    if (inCategory.length === 0) {
      return null;
    }
    return (
      <div key={category} className="mb-3">
        <h3 className="process-palette__group">{label}</h3>
        <ul className="list-unstyled d-grid gap-2 mb-0" aria-label={label}>
          {inCategory.map((spec) => (
            <PaletteItem key={spec.kind} spec={spec} onAdd={onAdd} />
          ))}
        </ul>
      </div>
    );
  });
}

/** A busca e os grupos dos blocos que casam com ela. */
function PaletteCatalog({ specs, onAdd }: Readonly<PaletteGroupsProps>) {
  const [query, setQuery] = useState('');
  const matches = searchBlockSpecs({ specs, query });
  return (
    <>
      <BlockCatalogSearch
        query={query}
        matchCount={matches.length}
        onChange={setQuery}
      />
      <PaletteGroups specs={matches} onAdd={onAdd} />
    </>
  );
}

interface PaletteBodyProps {
  readonly catalog: BlockCatalog;
  readonly onAdd: (kind: BlockKind) => void;
}

/** A busca e os grupos de blocos, ou o estado da leitura do catálogo de nós: carregando ou falha com nova tentativa. */
function PaletteBody({ catalog, onAdd }: Readonly<PaletteBodyProps>) {
  if (catalog.kind === 'loading') {
    return (
      <output className="d-block small text-body-secondary">
        Carregando os blocos…
      </output>
    );
  }
  if (catalog.kind === 'failed') {
    return (
      <div role="alert" className="small">
        <p className="mb-2">{`Não foi possível carregar os blocos. ${catalog.message}`}</p>
        <CButton
          color="primary"
          variant="outline"
          size="sm"
          type="button"
          onClick={catalog.retry}
        >
          Tentar de novo
        </CButton>
      </div>
    );
  }
  return <PaletteCatalog specs={catalog.specs} onAdd={onAdd} />;
}

/**
 * Biblioteca de blocos, agrupada por categoria, com os tipos que o serviço oferece e a busca entre eles. O item inteiro
 * é arrastável, e o botão "+" insere no centro do canvas, que é o caminho pelo teclado. O arraste fica no item, e não no
 * botão, porque o Firefox não arrasta elemento `button`.
 */
export function BlockPalette({ onAdd }: Readonly<BlockPaletteProps>) {
  const headingId = useId();
  const catalog = useBlockCatalog();
  return (
    <section aria-labelledby={headingId}>
      <h2 id={headingId} className="h6">
        Blocos
      </h2>
      <p className="small text-body-secondary">
        Arraste para o canvas ou use o + para inserir no centro.
      </p>
      <PaletteBody catalog={catalog} onAdd={onAdd} />
    </section>
  );
}
