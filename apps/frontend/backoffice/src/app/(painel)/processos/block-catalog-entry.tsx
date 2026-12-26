import { BlockSymbol } from './block-symbol';
import { notationCaption } from './model/block-notation';
import { entryNotation, type LibraryEntry } from './model/library-blocks';

/** Identificadores dos textos, para um controle se nomear pelo nome e pela dica e se descrever pela legenda. */
export interface BlockCatalogEntryIds {
  readonly label: string;
  readonly hint: string;
  readonly caption: string;
}

export interface BlockCatalogEntryProps {
  readonly spec: LibraryEntry;
  readonly ids?: BlockCatalogEntryIds;
}

/** Um tipo de bloco, ou um bloco pronto, na biblioteca e no seletor: o símbolo, o nome, a dica e o nome em BPMN. */
export function BlockCatalogEntry({
  spec,
  ids,
}: Readonly<BlockCatalogEntryProps>) {
  const notation = entryNotation(spec);
  return (
    <>
      <BlockSymbol notation={notation} />
      <span className="flex-grow-1">
        <span id={ids?.label} className="d-block fw-semibold">
          {spec.label}
        </span>
        <span
          id={ids?.hint}
          className="d-block small process-catalog-entry__note"
        >
          {spec.hint}
        </span>
        <span
          id={ids?.caption}
          className="d-block small process-catalog-entry__note"
        >
          {notationCaption(notation)}
        </span>
      </span>
    </>
  );
}
