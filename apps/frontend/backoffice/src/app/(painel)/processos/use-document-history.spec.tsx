import { act, renderHook } from '@testing-library/react';
import { NodeChangeset } from '@xyflow/react';

import { createEditorDocument, type EditorDocument } from './editor-document';
import { sampleProcess } from './model/sample-process';
import type { ProcessNode } from './process-graph';
import { useDocumentHistory } from './use-document-history';

function setup() {
  const initial = createEditorDocument({ graph: sampleProcess });
  return renderHook(() => useDocumentHistory(() => initial)).result;
}

type History = ReturnType<typeof setup>;

function renameLanes(document: EditorDocument): EditorDocument {
  return { ...document, lanes: [{ id: 'l-1', name: 'Compras', width: 256 }] };
}

function change(result: History) {
  act(() => result.current.changeDocument({ update: renameLanes }));
}

function move(result: History, x: number, dragging: boolean) {
  act(() =>
    result.current.onNodesChange(
      new NodeChangeset<ProcessNode>([
        { id: 'task-1', type: 'position', position: { x, y: 320 }, dragging },
      ]),
    ),
  );
}

describe('useDocumentHistory: contador de mudanças', () => {
  it('começa em zero', () => {
    expect(setup().current.editorChange).toBe(0);
  });

  it('conta a mudança, o desfazer e o refazer', () => {
    const result = setup();

    change(result);
    expect(result.current.editorChange).toBe(1);
    act(() => result.current.undo());
    expect(result.current.editorChange).toBe(2);
    act(() => result.current.redo());
    expect(result.current.editorChange).toBe(3);
  });

  it('sobe durante o arrasto, para a resposta atrasada ficar obsoleta', () => {
    const result = setup();

    act(() => result.current.onDragStart());
    move(result, 480, true);
    move(result, 640, false);
    act(() => result.current.onDragStop());

    expect(result.current.editorChange).toBeGreaterThan(0);
  });

  it('não conta seleção, mudança sem efeito nem desfazer sem histórico', () => {
    const result = setup();

    act(() => result.current.selectOnly({ nodeIds: ['task-1'] }));
    act(() => result.current.changeDocument({ update: (same) => same }));
    act(() => result.current.undo());
    act(() => result.current.redo());

    expect(result.current.editorChange).toBe(0);
  });
});
