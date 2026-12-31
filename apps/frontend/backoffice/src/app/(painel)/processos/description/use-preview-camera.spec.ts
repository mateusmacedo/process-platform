import { renderHook } from '@testing-library/react';

import { block } from '../model/test-graph';
import { toProcessGraph } from '../process-graph';
import { WHOLE_DRAWING_VIEW } from '../whole-drawing-view';
import type { CanvasPreview } from './canvas-preview';
import { usePreviewCamera } from './use-preview-canvas';

const fitView = vi.fn(() => Promise.resolve(true));
const setCenter = vi.fn(() => Promise.resolve(true));
const canvas = { width: 900, height: 600 };

vi.mock('@xyflow/react', async (importOriginal) => ({
  ...(await importOriginal<object>()),
  useReactFlow: () => ({
    fitView,
    setCenter,
    getViewport: () => ({ x: 0, y: 0, zoom: 1 }),
  }),
  useViewportStore: (select: (state: typeof canvas) => number) =>
    select(canvas),
}));

interface CameraProps {
  readonly preview: CanvasPreview | undefined;
}

function previewAt(y: number, ids = ['n1']): CanvasPreview {
  const steps = ids.map((id) => ({
    ...block({ id, type: 'task' }),
    position: { x: 0, y },
  }));
  return {
    graph: toProcessGraph({ nodes: steps, edges: [] }),
    lanes: [],
    proposedIds: new Set(ids),
    complete: false,
  };
}

function settledAt(y: number, ids?: string[]): CanvasPreview {
  return { ...previewAt(y, ids), complete: true };
}

function follow(preview: CanvasPreview | undefined) {
  const initialProps: CameraProps = { preview };
  return renderHook((props: CameraProps) => usePreviewCamera(props.preview), {
    initialProps,
  });
}

describe('usePreviewCamera', () => {
  beforeEach(() => {
    fitView.mockClear();
    setCenter.mockClear();
    canvas.width = 900;
  });

  it('leva a câmera ao bloco que nasceu fora da vista', () => {
    follow(previewAt(2000));

    expect(setCenter).toHaveBeenCalledWith(0, 2000, expect.anything());
  });

  it('não se move por um bloco que já está à vista', () => {
    follow(previewAt(100));

    expect(setCenter).not.toHaveBeenCalled();
  });

  it('enquadra o desenho inteiro quando a prévia termina', () => {
    const { rerender } = follow(previewAt(100));
    expect(fitView).not.toHaveBeenCalled();

    rerender({ preview: undefined });

    expect(fitView).toHaveBeenCalledExactlyOnceWith(WHOLE_DRAWING_VIEW);
  });

  it('enquadra o desenho inteiro quando a geração termina', () => {
    const { rerender } = follow(previewAt(100));

    rerender({ preview: settledAt(100) });

    expect(fitView).toHaveBeenCalledExactlyOnceWith(WHOLE_DRAWING_VIEW);
  });

  it('enquadra de novo quando os blocos da proposta pronta mudam, e não quando só os dados mudam', () => {
    const { rerender } = follow(settledAt(100, ['n1', 'n2']));
    fitView.mockClear();

    rerender({ preview: settledAt(100, ['n1', 'n2']) });
    expect(fitView).not.toHaveBeenCalled();

    rerender({ preview: settledAt(100, ['n1']) });
    expect(fitView).toHaveBeenCalledExactlyOnceWith(WHOLE_DRAWING_VIEW);
  });

  it('não enquadra a geração terminada depois que a pessoa mexe', () => {
    const { result, rerender } = follow(previewAt(100));
    result.current.markMoved(new MouseEvent('mousedown'));

    rerender({ preview: settledAt(100) });

    expect(fitView).not.toHaveBeenCalled();
  });

  it('fica onde a pessoa a pôs, depois que ela mexe', () => {
    const { result, rerender } = follow(previewAt(100));
    result.current.markMoved(new MouseEvent('mousedown'));

    rerender({ preview: undefined });

    expect(fitView).not.toHaveBeenCalled();
  });

  it('o movimento que veio do código não conta como da pessoa', () => {
    const { result, rerender } = follow(previewAt(100));
    result.current.markMoved(null);

    rerender({ preview: undefined });

    expect(fitView).toHaveBeenCalledOnce();
  });

  it('não enquadra sem prévia nem num canvas pequeno demais', () => {
    follow(undefined);
    canvas.width = 100;
    const { rerender } = follow(previewAt(2000));

    rerender({ preview: undefined });

    expect(fitView).not.toHaveBeenCalled();
    expect(setCenter).not.toHaveBeenCalled();
  });
});
