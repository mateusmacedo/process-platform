import type { FitViewOptions } from '@xyflow/react';

/** A margem que o React Flow dá a cada painel sobre o canvas, em px. */
const PANEL_MARGIN = 15;
/** A largura do minimapa do React Flow, em px. */
const MINIMAP_WIDTH = 200;
/** A largura de um botão dos controles de zoom, em px. */
const CONTROL_WIDTH = 26;
/** A folga entre o desenho e o que fica por cima do canvas, em px. */
const GAP = 16;

/**
 * O menor zoom do canvas.
 *
 * WHY: o padrão do React Flow é 0,5, e com ele um processo grande não cabe na tela nem no "Ajustar à tela"; a visão
 * geral vem primeiro, e o painel leva ao bloco que interessa.
 */
export const WHOLE_DRAWING_MIN_ZOOM = 0.1;

/**
 * O enquadramento do desenho inteiro, ao abrir o canvas e em "Ajustar à tela".
 *
 * WHY: os controles de zoom e o minimapa ficam por cima dos cantos de baixo do canvas, e o bloco que cai sob um deles
 * não recebe o clique; as faixas dos dois ficam fora do enquadramento.
 */
export const WHOLE_DRAWING_VIEW: FitViewOptions = {
  maxZoom: 1.2,
  padding: {
    top: `${GAP}px`,
    bottom: `${GAP}px`,
    left: `${PANEL_MARGIN + CONTROL_WIDTH + GAP}px`,
    right: `${PANEL_MARGIN + MINIMAP_WIDTH + GAP}px`,
  },
};
