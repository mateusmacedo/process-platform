import { createEvent, fireEvent, render, screen } from '@testing-library/react';

import type { StepField } from '@/shared/process/fields';

import { type ProcessNode, toProcessGraph } from '../process-graph';
import { FormAssembly } from './form-assembly';
import {
  amount,
  note,
  origin,
  STEP_ID,
  stepGraph,
} from './form-builder-test-kit';
import { type FormBuilderEditor, useFormBuilder } from './use-form-builder';
import { FORM_FIELD_DRAG_TYPE, FORM_FIELD_ROW } from './use-form-drag';

const ROW_HEIGHT = 100;

/** Alturas do ponteiro com os três campos empilhados, cada um com `ROW_HEIGHT`: os meios ficam em 50, 150 e 250. */
const ABOVE_FIRST = 10;
const BEFORE_SECOND = 120;
const AFTER_SECOND = 180;
const BEFORE_THIRD = 170;
const BELOW_LAST = 290;

function editorMock() {
  return {
    insertStepField: vi.fn(() => 'new-field'),
    moveStepField: vi.fn(),
    createFieldId: vi.fn(),
    updateStepField: vi.fn(),
    removeStepField: vi.fn(),
    canUndo: false,
    canRedo: false,
    undo: vi.fn(),
    redo: vi.fn(),
  } satisfies FormBuilderEditor;
}

interface AssemblyProps {
  readonly node: ProcessNode;
  readonly editor: FormBuilderEditor;
  readonly readOnly: boolean;
}

function Assembly({ node, editor, readOnly }: Readonly<AssemblyProps>) {
  const builder = useFormBuilder({ node, editor });
  return (
    <FormAssembly
      node={node}
      issues={[]}
      builder={builder}
      readOnly={readOnly}
      onChangeField={editor.updateStepField}
      createId={editor.createFieldId}
    />
  );
}

interface RenderParams {
  readonly fields?: readonly StepField[];
  readonly readOnly?: boolean;
}

function renderAssembly({
  fields = [amount, origin, note],
  readOnly = false,
}: Readonly<RenderParams> = {}) {
  const node = toProcessGraph(stepGraph(fields)).nodes[0] as ProcessNode;
  const editor = editorMock();
  render(<Assembly node={node} editor={editor} readOnly={readOnly} />);
  return editor;
}

function form(): HTMLElement {
  return screen.getByRole('region', { name: 'Campos a preencher' });
}

function rows(): HTMLElement[] {
  return [...form().querySelectorAll<HTMLElement>(`[${FORM_FIELD_ROW}]`)];
}

function row(position: number): HTMLElement {
  return rows()[position - 1] as HTMLElement;
}

function paletteItem(type: string): HTMLElement {
  return screen
    .getByRole('button', { name: `Incluir ${type}` })
    .closest('li') as HTMLElement;
}

/** Marcas do vão na lista: `antes 2` é a borda de cima do segundo campo, `depois 3` a de baixo do terceiro. */
function marks(): string[] {
  return rows().flatMap((element, index) => {
    const found: string[] = [];
    if (element.classList.contains('form-builder__field--drop-before')) {
      found.push(`antes ${index + 1}`);
    }
    if (element.classList.contains('form-builder__field--drop-after')) {
      found.push(`depois ${index + 1}`);
    }
    return found;
  });
}

function isReceiving(): boolean {
  return form().classList.contains('form-builder__form--receiving');
}

function transfer() {
  return { setData: vi.fn(), effectAllowed: 'none' };
}

function startDrag(source: HTMLElement) {
  const dataTransfer = transfer();
  fireEvent.dragStart(source, { dataTransfer });
  return dataTransfer;
}

interface PointerEventParams {
  readonly event: Event;
  readonly pointerY: number;
}

/** NOTE: o jsdom não tem `DragEvent`, então a altura do ponteiro é posta no evento à mão. */
function pointerEvent({ event, pointerY }: Readonly<PointerEventParams>) {
  Object.defineProperty(event, 'clientY', { value: pointerY });
  return fireEvent(form(), event);
}

function dragOver(pointerY: number): boolean {
  return pointerEvent({ event: createEvent.dragOver(form()), pointerY });
}

function drop(pointerY: number): boolean {
  return pointerEvent({ event: createEvent.drop(form()), pointerY });
}

interface LeaveParams {
  readonly from: HTMLElement;
  readonly to: EventTarget | null;
}

function leave({ from, to }: Readonly<LeaveParams>) {
  const event = createEvent.dragLeave(from);
  Object.defineProperty(event, 'relatedTarget', { value: to });
  fireEvent(from, event);
}

beforeEach(() => {
  vi.spyOn(Element.prototype, 'getBoundingClientRect').mockImplementation(
    function (this: Element) {
      const index = Number(this.getAttribute(FORM_FIELD_ROW));
      return { top: index * ROW_HEIGHT, height: ROW_HEIGHT } as DOMRect;
    },
  );
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('arraste de um tipo de campo', () => {
  it.each([
    { where: 'no começo', pointerY: ABOVE_FIRST, index: 0 },
    { where: 'no meio', pointerY: BEFORE_THIRD, index: 2 },
    { where: 'no fim', pointerY: BELOW_LAST, index: 3 },
  ])('inclui o tipo solto $where da lista', ({ pointerY, index }) => {
    const commands = renderAssembly();
    startDrag(paletteItem('Data'));

    dragOver(pointerY);
    drop(pointerY);

    expect(commands.insertStepField).toHaveBeenCalledExactlyOnceWith({
      nodeId: STEP_ID,
      type: 'date',
      index,
    });
  });

  it('inclui o tipo solto na lista vazia', () => {
    const commands = renderAssembly({ fields: [] });
    startDrag(paletteItem('Número'));

    dragOver(BELOW_LAST);
    drop(BELOW_LAST);

    expect(commands.insertStepField).toHaveBeenCalledExactlyOnceWith({
      nodeId: STEP_ID,
      type: 'number',
      index: 0,
    });
  });

  it('aceita o arraste como cópia, com um tipo de dado só do construtor', () => {
    renderAssembly();

    const dataTransfer = startDrag(paletteItem('Data'));

    expect(dataTransfer.setData).toHaveBeenCalledWith(
      FORM_FIELD_DRAG_TYPE,
      'type',
    );
    expect(dataTransfer.effectAllowed).toBe('copy');
    expect(dragOver(ABOVE_FIRST)).toBe(false);
  });
});

describe('arraste de um campo', () => {
  it.each([
    { movement: 'abaixo', from: 1, pointerY: BELOW_LAST, toIndex: 2 },
    { movement: 'acima', from: 3, pointerY: ABOVE_FIRST, toIndex: 0 },
  ])('move o campo solto mais $movement', ({ from, pointerY, toIndex }) => {
    const commands = renderAssembly();
    const fieldId = [amount, origin, note][from - 1]?.id;
    const dataTransfer = startDrag(row(from));

    dragOver(pointerY);
    drop(pointerY);

    expect(dataTransfer.effectAllowed).toBe('move');
    expect(commands.moveStepField).toHaveBeenCalledExactlyOnceWith({
      nodeId: STEP_ID,
      fieldId,
      toIndex,
    });
  });

  it.each([
    { where: 'antes dele', pointerY: BEFORE_SECOND },
    { where: 'depois dele', pointerY: AFTER_SECOND },
  ])(
    'não muda nada nem marca vão quando o campo é solto no vão $where',
    ({ pointerY }) => {
      const commands = renderAssembly();
      startDrag(row(2));

      dragOver(pointerY);

      expect(marks()).toEqual([]);
      expect(isReceiving()).toBe(false);
      drop(pointerY);
      expect(commands.moveStepField).not.toHaveBeenCalled();
      expect(commands.insertStepField).not.toHaveBeenCalled();
    },
  );
});

describe('vão de destino', () => {
  it.each([
    { where: 'antes do primeiro', pointerY: ABOVE_FIRST, mark: 'antes 1' },
    { where: 'antes do segundo', pointerY: BEFORE_SECOND, mark: 'antes 2' },
    { where: 'depois do último', pointerY: BELOW_LAST, mark: 'depois 3' },
  ])('marca o vão $where', ({ pointerY, mark }) => {
    renderAssembly();
    startDrag(paletteItem('Data'));

    dragOver(pointerY);

    expect(marks()).toEqual([mark]);
    expect(isReceiving()).toBe(true);
  });

  it.each([
    { destination: 'para fora dela', to: () => document.body },
    { destination: 'para fora da janela', to: () => null },
  ])('some quando o arraste sai da área $destination', ({ to }) => {
    renderAssembly();
    startDrag(paletteItem('Data'));
    dragOver(BEFORE_SECOND);

    leave({ from: form(), to: to() });

    expect(marks()).toEqual([]);
    expect(isReceiving()).toBe(false);
  });

  it('continua quando o arraste passa de um item para outro dentro da área', () => {
    renderAssembly();
    startDrag(paletteItem('Data'));
    dragOver(BEFORE_SECOND);

    leave({ from: row(1), to: row(2) });

    expect(marks()).toEqual(['antes 2']);
  });

  it.each([
    { source: 'do tipo', find: () => paletteItem('Data') },
    { source: 'do campo', find: () => row(3) },
  ])('some quando o arraste $source termina sem soltar', ({ find }) => {
    renderAssembly();
    const source = find();
    startDrag(source);
    dragOver(ABOVE_FIRST);

    fireEvent.dragEnd(source);

    expect(marks()).toEqual([]);
    expect(dragOver(ABOVE_FIRST)).toBe(true);
  });

  it('some depois de soltar', () => {
    renderAssembly();
    startDrag(paletteItem('Data'));
    dragOver(ABOVE_FIRST);

    drop(ABOVE_FIRST);

    expect(marks()).toEqual([]);
    expect(isReceiving()).toBe(false);
  });
});

describe('arraste que o construtor não aceita', () => {
  it('ignora o que não nasceu no construtor', () => {
    const commands = renderAssembly();

    expect(dragOver(ABOVE_FIRST)).toBe(true);
    expect(drop(ABOVE_FIRST)).toBe(true);
    expect(marks()).toEqual([]);
    expect(commands.insertStepField).not.toHaveBeenCalled();
    expect(commands.moveStepField).not.toHaveBeenCalled();
  });

  it('não aceita arraste em somente leitura', () => {
    const commands = renderAssembly({ readOnly: true });
    expect(row(1).getAttribute('draggable')).toBe('false');
    startDrag(row(1));

    expect(dragOver(BELOW_LAST)).toBe(true);
    expect(drop(BELOW_LAST)).toBe(true);
    expect(marks()).toEqual([]);
    expect(commands.moveStepField).not.toHaveBeenCalled();
  });
});
