import type { StarterProcess } from './catalog-seed';
import {
  PURCHASE_DESCRIPTION,
  PURCHASE_NAME,
  purchaseDrawing,
} from './demo/purchase-request';

/**
 * Processo com que o catálogo do navegador começa: o Pedido de compra da loja de móveis, no desenho que os dados de
 * demonstração da API publicam por último. Assim os dois modos do painel mostram o mesmo exemplo.
 */
export function starterProcess(): StarterProcess {
  return {
    name: PURCHASE_NAME,
    description: PURCHASE_DESCRIPTION,
    drawing: purchaseDrawing({ byAmount: true }),
  };
}
