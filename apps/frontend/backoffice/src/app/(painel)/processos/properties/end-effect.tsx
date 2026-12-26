import type { EventTriggerType } from '../model/declarations';

/** O que cada resultado do Fim faz quando a execução chega nele. O tempo não é resultado de um Fim. */
const END_EFFECTS: Readonly<Partial<Record<EventTriggerType, string>>> = {
  message: 'Envia a mensagem e encerra este caminho.',
  signal:
    'Avisa todas as execuções que esperam este sinal e encerra este caminho.',
  escalation:
    'Avisa a borda que captura a escalação e encerra este caminho. Sem captura, o aviso fica só na linha do tempo.',
  error:
    'Encerra o nível em que o Fim está e entrega o erro à borda que o captura. Sem captura, a execução abre um incidente para uma pessoa resolver.',
  terminate:
    'Encerra tudo o que ainda está aberto neste nível: tarefas, esperas, prazos, subprocessos e os outros caminhos. O que já foi feito não é desfeito: mensagem enviada, chamada a outro sistema e etapa concluída continuam valendo. Num subprocesso, só ele termina, e o processo de fora segue.',
};

export interface EndEffectProps {
  readonly type: EventTriggerType;
}

/** O efeito de um resultado do Fim, em uma ou duas frases. */
export function EndEffect({ type }: Readonly<EndEffectProps>) {
  const effect = END_EFFECTS[type];
  return effect === undefined ? null : (
    <p className="form-text mt-1 mb-1">{effect}</p>
  );
}
