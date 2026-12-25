import type { EventDefinitionType } from '../model/declarations';

export interface DeclarationTexts {
  readonly tabLabel: string;
  readonly empty: string;
  /** Ajuda do código ou, no sinal e na mensagem, do nome, que é por onde eles são entregues. */
  readonly codeHelp?: string;
  readonly nameHelp?: string;
  readonly structureLabel: string;
  /** "o mesmo erro", "a mesma escalação". */
  readonly same: string;
}

export const DECLARATION_TEXTS: Readonly<
  Record<EventDefinitionType, DeclarationTexts>
> = {
  message: {
    tabLabel: 'Mensagens',
    empty:
      'Nenhuma mensagem definida. O Enviar mensagem, o Fim ou o Lançar evento envia uma mensagem, que o Receber mensagem, a espera ou a borda de uma atividade recebe.',
    nameHelp:
      'É pelo nome que a mensagem chega à espera de outra execução do espaço, venha ela de um processo ou de uma integração. Com várias execuções à espera, a chave da aba Correlação diz qual a recebe.',
    structureLabel: 'Dados que a mensagem leva',
    same: 'a mesma mensagem',
  },
  signal: {
    tabLabel: 'Sinais',
    empty:
      'Nenhum sinal definido. O Fim ou o Lançar evento lança um sinal, que a espera ou a borda de uma atividade recebe.',
    nameHelp:
      'É pelo nome que o sinal é entregue, também às execuções de outros processos do espaço e pelas integrações.',
    structureLabel: 'Dados que o sinal leva',
    same: 'o mesmo sinal',
  },
  error: {
    tabLabel: 'Erros',
    empty:
      'Nenhum erro definido. O Fim lança um erro e a borda de uma atividade o captura.',
    codeHelp:
      'É pelo código que a borda captura o erro. O Fim que lança o erro exige o código.',
    structureLabel: 'Dados que o erro leva',
    same: 'o mesmo erro',
  },
  escalation: {
    tabLabel: 'Escalações',
    empty:
      'Nenhuma escalação definida. O Fim ou o Lançar evento lança uma escalação e a borda de uma atividade a captura.',
    codeHelp:
      'É pelo código que a borda captura a escalação. O evento que lança a escalação exige o código.',
    structureLabel: 'Dados que a escalação leva',
    same: 'a mesma escalação',
  },
};
