import { allCards } from './model/board';
import { cardTypesOf } from './model/card-types';
import { BoardToolbar } from './toolbar/board-toolbar';
import { hiddenLanesProps } from './toolbar/hidden-lanes-props';
import type { BoardScreen } from './use-board-screen';

export interface BoardToolbarAreaProps {
  readonly screen: BoardScreen;
  /** O quadro tem a janela "Configurar quadro". */
  readonly hasSettings: boolean;
}

/** Barra do quadro ligada ao estado da tela: busca, filtro, visão, colunas ocultas e ações gerais. */
export function BoardToolbarArea({
  screen,
  hasSettings,
}: Readonly<BoardToolbarAreaProps>) {
  const { board, commands, filter, focus } = screen;
  const { listDialogs } = screen.windows;
  const cards = allCards(screen.shown);
  const matchCount = filter.filtering
    ? cards.filter(filter.matches).length
    : null;

  return (
    <BoardToolbar
      instructionsId={screen.instructionsId}
      search={{
        inputRef: screen.searchRef,
        query: filter.query,
        matchCount,
        totalCount: cards.length,
        onChange: filter.setQuery,
      }}
      filter={{
        labels: board.labels,
        selected: filter.activeLabels,
        onToggle: filter.toggleLabel,
        onClear: filter.clearLabels,
        onManage: () => listDialogs.show('labels'),
      }}
      typeFilter={{
        types: cardTypesOf(board),
        selected: filter.activeTypes,
        onToggle: filter.toggleType,
        onClear: filter.clearTypes,
        onManage: () => listDialogs.show('card-types'),
      }}
      hierarchy={{ value: filter.hierarchy, onChange: filter.setHierarchy }}
      view={{ view: screen.view, onChange: screen.setView }}
      hiddenLanes={hiddenLanesProps({ board, commands, focus })}
      archivedCount={board.archive.length}
      archivedMore={screen.archivePages?.hasMore}
      onOpenArchive={() => listDialogs.show('archive')}
      onOpenSettings={
        hasSettings ? () => listDialogs.show('settings') : undefined
      }
    />
  );
}
