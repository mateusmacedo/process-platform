import type { AriaLabelConfig } from '@xyflow/react';

import { ariaLabels } from '../aria-labels';

const SELECTABLE_BLOCK =
  'Pressione Enter ou Espaço para selecionar o bloco e ver os dados da etapa. Depois, as setas o movem nesta tela; o desenho publicado não muda.';

/**
 * Textos de acessibilidade do diagrama da execução: os do editor, sem as instruções de remover e de ligar, que aqui
 * não valem. Selecionar abre os detalhes da etapa, e mover só arruma a tela.
 */
export const viewerAriaLabels: Partial<AriaLabelConfig> = {
  ...ariaLabels,
  'node.a11yDescription.default': SELECTABLE_BLOCK,
  'node.a11yDescription.keyboardDisabled': SELECTABLE_BLOCK,
  'edge.a11yDescription.default':
    'Conexão do diagrama da execução, somente leitura.',
  'controls.ariaLabel': 'Controles do diagrama',
  'controls.fitView.ariaLabel': 'Ajustar à tela',
};
