import { MAX_PASSES } from '../model/fields';

/** O que acontece com o ciclo que não passa por um Laço, para quem o desenha saber antes de publicar. */
export function CycleNote() {
  return (
    <p className="small text-body-secondary mb-3">
      O fluxo volta por aqui sem passar por um Laço. A execução aceita{' '}
      {MAX_PASSES} voltas; na seguinte, ela para e abre uma intervenção. Para
      escolher outro número, use um Laço.
    </p>
  );
}
