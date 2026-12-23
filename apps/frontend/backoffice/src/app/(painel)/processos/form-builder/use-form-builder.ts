import { useId, useState } from 'react';
import { flushSync } from 'react-dom';
import { useAnnouncement } from '@/shared/hooks/use-announcement';
import { stepFieldName } from '@/shared/process/field-keys';
import type { FieldType, StepField } from '@/shared/process/fields';
import { fieldTypeLabel } from '../model/step-fields';
import type { ProcessNode } from '../process-graph';
import type { StepFieldCommands } from '../properties/panel-commands';
import { focusFirst, useFocusRecovery } from './use-focus-recovery';

/** Os controles de um campo na lista que recebem o foco de volta. */
export type FieldControl = 'select' | 'up' | 'down';

export type StepDirection = Exclude<FieldControl, 'select'>;

export interface InsertAt {
  readonly type: FieldType;
  readonly index: number;
}

export interface MoveTo {
  readonly fieldId: string;
  readonly toIndex: number;
}

export interface StepTo {
  readonly fieldId: string;
  readonly direction: StepDirection;
}

export interface ControlIdParams {
  readonly fieldId: string;
  readonly control: FieldControl;
}

/** O que o construtor usa do editor: os comandos dos campos e o histórico. */
export interface FormBuilderEditor extends StepFieldCommands {
  readonly canUndo: boolean;
  readonly canRedo: boolean;
  readonly undo: () => void;
  readonly redo: () => void;
}

export interface UseFormBuilderParams {
  readonly node: ProcessNode;
  readonly editor: FormBuilderEditor;
}

const NO_FIELDS: readonly StepField[] = [];

/**
 * Estado do construtor sobre os campos de um bloco: o campo selecionado, o aviso ao leitor de tela e as ações, que
 * viram comandos do editor.
 *
 * WHY: mover troca o campo de lugar no DOM e remover o tira, e nos dois casos o foco cairia no corpo da página; o render
 * síncrono deixa o controle pronto para recebê-lo.
 */
export function useFormBuilder({
  node,
  editor,
}: Readonly<UseFormBuilderParams>) {
  const baseId = useId();
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const { announcement, announce } = useAnnouncement();
  const nodeId = node.id;
  const fields = node.data.fields ?? NO_FIELDS;
  const areaId = `${baseId}-area`;
  const bodyId = `${baseId}-body`;
  useFocusRecovery({
    fields,
    canUndo: editor.canUndo,
    canRedo: editor.canRedo,
    targets: [areaId, bodyId],
  });

  function controlId({ fieldId, control }: ControlIdParams): string {
    return `${baseId}-${control}-${fieldId}`;
  }

  function indexOf(fieldId: string | null): number {
    return fields.findIndex((field) => field.id === fieldId);
  }

  function nameAt(index: number): string {
    return stepFieldName({ field: fields[index], position: index + 1 });
  }

  function insert({ type, index }: InsertAt) {
    setSelectedId(editor.insertStepField({ nodeId, type, index }));
    announce(
      `Campo incluído na posição ${index + 1}: ${fieldTypeLabel(type)}.`,
    );
  }

  function insertAfterSelected(type: FieldType) {
    const selectedIndex = indexOf(selectedId);
    const index = selectedIndex === -1 ? fields.length : selectedIndex + 1;
    insert({ type, index });
  }

  function move({ fieldId, toIndex }: MoveTo) {
    const fromIndex = indexOf(fieldId);
    if (fromIndex === -1 || fromIndex === toIndex) {
      return;
    }
    const name = nameAt(fromIndex);
    flushSync(() => {
      editor.moveStepField({ nodeId, fieldId, toIndex });
      setSelectedId(fieldId);
    });
    announce(`${name} foi para a posição ${toIndex + 1} de ${fields.length}.`);
  }

  function step({ fieldId, direction }: StepTo) {
    const fromIndex = indexOf(fieldId);
    const toIndex = direction === 'up' ? fromIndex - 1 : fromIndex + 1;
    const opposite = direction === 'up' ? 'down' : 'up';
    move({ fieldId, toIndex });
    focusFirst([
      controlId({ fieldId, control: direction }),
      controlId({ fieldId, control: opposite }),
    ]);
  }

  function remove(fieldId: string) {
    const index = indexOf(fieldId);
    const name = nameAt(index);
    const neighbor = fields[index + 1] ?? fields[index - 1];
    flushSync(() => editor.removeStepField({ nodeId, fieldId }));
    announce(`Campo removido: ${name}.`);
    focusFirst([
      neighbor === undefined
        ? areaId
        : controlId({ fieldId: neighbor.id, control: 'select' }),
    ]);
  }

  function undo() {
    editor.undo();
    announce('Última mudança desfeita.');
  }

  function redo() {
    editor.redo();
    announce('Mudança refeita.');
  }

  return {
    fields,
    selectedId,
    announcement,
    areaId,
    bodyId,
    controlId,
    select: setSelectedId,
    insert,
    insertAfterSelected,
    move,
    step,
    remove,
    undo,
    redo,
  };
}

export type FormBuilder = ReturnType<typeof useFormBuilder>;
