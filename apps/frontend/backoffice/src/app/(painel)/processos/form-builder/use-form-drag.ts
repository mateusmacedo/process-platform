import { type DragEvent, useRef, useState } from 'react';

import type { FieldType } from '@/shared/process/fields';

import { indexInSlot, slotAt } from './drop-slot';
import type { InsertAt, MoveTo } from './use-form-builder';

/** Tipo próprio do dado arrastado: nenhum campo de texto da tela o aceita, então soltar fora da lista não escreve nada. */
export const FORM_FIELD_DRAG_TYPE = 'application/x-process-form-field';

/** Marca de cada campo na lista, pela qual o arraste mede as posições. */
export const FORM_FIELD_ROW = 'data-form-field';

type DragSource =
  | { readonly kind: 'type'; readonly type: FieldType }
  | {
      readonly kind: 'field';
      readonly fieldId: string;
      readonly fromIndex: number;
    };

export interface DragStart {
  readonly event: DragEvent<HTMLElement>;
  readonly source: DragSource;
}

export interface UseFormDragParams {
  readonly onInsert: (drop: InsertAt) => void;
  readonly onMove: (drop: MoveTo) => void;
}

function slotUnder(event: DragEvent<HTMLElement>): number {
  const rows = event.currentTarget.querySelectorAll(`[${FORM_FIELD_ROW}]`);
  const middles = [...rows].map((row) => {
    const { top, height } = row.getBoundingClientRect();
    return top + height / 2;
  });
  return slotAt({ pointerY: event.clientY, middles });
}

interface KeepsPlaceParams {
  readonly source: DragSource;
  readonly slot: number;
}

/** Soltar no vão logo antes ou logo depois do próprio campo não muda a ordem. */
function keepsPlace({ source, slot }: KeepsPlaceParams): boolean {
  return (
    source.kind === 'field' &&
    indexInSlot({ slot, fromIndex: source.fromIndex }) === source.fromIndex
  );
}

function hasLeft(event: DragEvent<HTMLElement>): boolean {
  const { currentTarget, relatedTarget } = event;
  return !(
    relatedTarget instanceof Node && currentTarget.contains(relatedTarget)
  );
}

/**
 * Arraste do construtor: um tipo da paleta entra na lista, e um campo muda de posição. `slot` é o vão em que o item
 * cairia agora, para a lista mostrar o lugar; fica nulo fora da lista e onde soltar não mudaria nada.
 *
 * NOTE: a origem fica numa ref porque o navegador só deixa ler o dado arrastado ao soltar.
 */
export function useFormDrag({ onInsert, onMove }: Readonly<UseFormDragParams>) {
  const dragged = useRef<DragSource | null>(null);
  const [slot, setSlot] = useState<number | null>(null);

  function start({ event, source }: DragStart) {
    dragged.current = source;
    event.dataTransfer.setData(FORM_FIELD_DRAG_TYPE, source.kind);
    event.dataTransfer.effectAllowed = source.kind === 'type' ? 'copy' : 'move';
  }

  function end() {
    dragged.current = null;
    setSlot(null);
  }

  function onDragOver(event: DragEvent<HTMLElement>) {
    const source = dragged.current;
    if (source === null) {
      return;
    }
    event.preventDefault();
    const under = slotUnder(event);
    setSlot(keepsPlace({ source, slot: under }) ? null : under);
  }

  function onDragLeave(event: DragEvent<HTMLElement>) {
    if (hasLeft(event)) {
      setSlot(null);
    }
  }

  function onDrop(event: DragEvent<HTMLElement>) {
    const source = dragged.current;
    if (source === null) {
      return;
    }
    event.preventDefault();
    const under = slotUnder(event);
    end();
    if (source.kind === 'type') {
      onInsert({ type: source.type, index: under });
      return;
    }
    const { fieldId, fromIndex } = source;
    onMove({ fieldId, toIndex: indexInSlot({ slot: under, fromIndex }) });
  }

  return { slot, start, end, area: { onDragOver, onDragLeave, onDrop } };
}

export type FormDrag = ReturnType<typeof useFormDrag>;
