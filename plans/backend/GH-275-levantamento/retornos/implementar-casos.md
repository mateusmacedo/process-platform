# Retorno: casos da avaliação (31/12/2026)

## summary

Os 18 casos foram escritos: D-02 a D-14 (describeProcess) e P-01 a P-05 (editDeadline). O total da avaliação vai de 34 para 52 entradas, o que pesa no teto de gasto da rodada paga. O grupo P é novo, e o mapa de `hasTheCasesOfEveryGroup` passou a D=18 e P=5. `biome check` pelo `heavy-run` na pasta `cases` passou (46 arquivos, nada a corrigir). Nenhum roteiro rodou pelo Gradle: a aceitação pela conferência real saiu só da leitura de `ProposalReview`, `ProposedDesign` e `SuggestedParts`. Os casos foram escritos contra o `EvaluationCheck.java` de sha256 `acaf4c778162...`. Ele mudou durante o trabalho; nos trechos que os casos D e P usam, a semântica que li não mudou. A cópia do teste antes da edição está em `/tmp/claude-backups/20261231_131113/`. Nenhum commit, Gradle, chamada a fornecedor ou leitura de segredo.

## files

```json
[
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/D-02.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/D-03.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/D-04.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/D-05.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/D-06.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/D-07.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/D-08.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/D-09.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/D-10.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/D-11.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/D-12.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/D-13.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/D-14.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/P-01.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/P-02.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/P-03.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/P-04.json",
  "apps/backend/assistance/consumer/src/test/resources/evaluation/cases/P-05.json",
  "apps/backend/assistance/consumer/src/test/java/dev/processplatform/assistance/consumer/evaluation/EvaluationCasesTest.java"
]
```

## cases

```json
[
  {
    "id": "D-02",
    "text": "Toda compra começa com o solicitante informando o valor. Se for acima de R$ 1.000, a Diretoria precisa aprovar; se a Diretoria recusar, o processo acaba ali. Com a compra aprovada, ou nos demais casos, o setor de Compras faz o pedido ao fornecedor.",
    "proves": "Fronteira com \"acima de\": campo número, decisão, aprovação e setBranchComparison com > e 1000. Até 3 perguntas.",
    "loose": "Ids, rótulos, chaves, obrigatoriedade do valor, convergência (o modelo pode duplicar Compras), número de fins e qual dado é comparado.",
    "doubts": "Um desenho com <= 1000 no outro caminho e a Diretoria como padrão é equivalente e reprova. Aceitei porque o texto diz \"nos demais casos\"."
  },
  {
    "id": "D-03",
    "text": "O vendedor registra a proposta com o valor total. Propostas a partir de R$ 1.000 passam pela aprovação do gerente comercial, e quando ele reprova, a proposta é arquivada. As menores, e as que forem aprovadas, seguem para o envio ao cliente.",
    "proves": "Fronteira com \"a partir de\": campo número, decisão, aprovação e setBranchComparison com >= e 1000.",
    "loose": "O mesmo do D-02.",
    "doubts": "< 1000 no outro caminho com a aprovação como padrão reprova, pelo mesmo motivo do D-02."
  },
  {
    "id": "D-04",
    "text": "São só três passos, sempre nesta ordem e sem nenhuma exceção: o almoxarifado separa o material, o motorista faz a entrega e quem pediu assina o comprovante de recebimento.",
    "proves": "Sequência sem decisão: os tipos de bloco são exatamente início, três tarefas e fim, com ligação por out. Até 2 perguntas.",
    "loose": "Rótulos, responsáveis, campos e a ordem das três tarefas (só há uma ligação conferida por existência).",
    "doubts": "Exige início e fim em desenho vazio. A instrução do modelo não os pede com essas palavras; considerei que um desenho sem eles está incompleto."
  },
  {
    "id": "D-05",
    "text": "Quem abre um chamado informa a categoria: Hardware, Software ou Outros. Chamado de Hardware vai para a equipe de Infraestrutura, chamado de Software vai para a equipe de Sistemas e todos os outros vão para a Central de Atendimento. Quando a equipe resolve, o chamado é encerrado.",
    "proves": "Três caminhos: campo de escolha, decisão e comparações == Hardware e == Software.",
    "loose": "O terceiro caminho não é provado: não exigi setDefaultBranch, porque comparar os três valores sem padrão também é correto. Destino de cada ramo, fins e opções do campo ficam soltos.",
    "doubts": "Um desenho com só dois ramos passa. Falta contar ramos."
  },
  {
    "id": "D-06",
    "text": "O colaborador preenche o relatório de despesas com o valor total gasto. O gestor aprova ou reprova. Se ele reprovar, o relatório volta para o mesmo colaborador corrigir e mandar de novo para o gestor, quantas vezes for preciso. Aprovado, o financeiro faz o reembolso.",
    "proves": "O contrato aceita o ciclo por uma convergência (merge aceita várias entradas; tarefa e aprovação aceitam uma). Exige aprovação, merge e ligações por rejected e approved.",
    "loose": "Nada confere que rejected volta a um bloco anterior, nem se há tarefa de correção separada.",
    "doubts": "A aceitação do ciclo foi lida em ProposedDesign.connect, sem rodar. Não conferi se o validador de publicação do processo aceita o laço."
  },
  {
    "id": "D-07",
    "text": "O solicitante preenche um cadastro de compra com o nome do fornecedor (obrigatório), o valor da compra (um número, obrigatório), a data prevista de entrega, a forma de pagamento (obrigatória, escolhida entre Boleto, Pix e Cartão), uma caixa para marcar se é urgente e um texto longo para observações, que não é obrigatório. Depois o setor de Compras confere o cadastro.",
    "proves": "Formulário com seis tipos: texto e número obrigatórios, data, escolha obrigatória com as opções exatas, caixa de marcar e texto longo não obrigatório.",
    "loose": "Rótulos, chaves, obrigatoriedade da data e da caixa, e em que bloco os campos ficam.",
    "doubts": "As opções comparam lista com ordem; um modelo que reordene reprova. Mantive a ordem do texto."
  },
  {
    "id": "D-08",
    "text": "O funcionário pede férias informando quantos dias quer tirar. Antes de qualquer decisão, o RH confere o saldo dele. Feita a conferência, pedidos de mais de 20 dias precisam da aprovação do gerente, e se o gerente reprovar o pedido é encerrado. Os outros, e os aprovados, vão para o RH programar as férias.",
    "proves": "Condição sobre um campo de um passo anterior não imediato: campo número, decisão, aprovação e comparação > 20. A conferência real garante que o dado é de um bloco anterior.",
    "loose": "Qual bloco e campo são comparados e a presença do passo de conferência do saldo.",
    "doubts": "<= 20 no outro caminho com a aprovação como padrão reprova."
  },
  {
    "id": "D-09",
    "text": "Todo contrato novo passa por duas etapas. Primeiro o grupo \"Jurídico\" redige o resumo das cláusulas. Depois o grupo \"Financeiro\" lança o contrato no sistema de pagamentos. Cada etapa tem que cair para o grupo responsável por ela.",
    "proves": "Responsável citado por papel: setAssignee com Jurídico e com Financeiro.",
    "loose": "Que bloco recebe cada grupo: responsáveis trocados passam.",
    "doubts": "Comparação exata. As aspas reduzem a variação, mas \"grupo Jurídico\" reprovaria; uma conferência por trecho, sem diferenciar maiúsculas, seria mais firme."
  },
  {
    "id": "D-10",
    "text": "O colaborador pede um adiantamento informando o valor. O gestor tem 3 dias para aprovar ou reprovar, e se reprovar o processo acaba. Aprovado, o financeiro tem 6 horas para fazer o depósito.",
    "proves": "Prazo citado no texto: aprovação, setDeadline \"3 days\" e \"6 hours\".",
    "loose": "Que bloco recebe cada prazo: prazos trocados passam. Campos, fins e responsáveis.",
    "doubts": "\"72 hours\" reprovaria. O texto diz 3 dias, e a instrução pede quantidade inteira com unidade."
  },
  {
    "id": "D-11",
    "text": "Vou explicar como funciona a visita de fornecedor aqui, porque todo mês alguém pergunta. A gente mudou de prédio no ano passado e até hoje tem gente que vai parar no endereço antigo, mas isso é outra história. O que importa: quem vai receber a visita abre o agendamento com o nome do visitante e o dia. A copa, aliás, está sem a cafeteira grande, então quem quiser café que leve a própria garrafa; já reclamei duas vezes e nada. Com o agendamento aberto, a portaria anota o número do documento do visitante quando ele chega. O estacionamento lota depois das 9 horas e rende muita discussão no grupo, mas não é assunto deste processo. Por último, quem abriu o agendamento registra a saída do visitante. Era isso. Ah, e se sobrar bolo da reunião de sexta, avisem.",
    "proves": "Texto longo com assunto irrelevante no meio, inclusive um número de horas e um \"se\": só início, três tarefas e fim.",
    "loose": "Campos e responsáveis. Um prazo inventado a partir de \"9 horas\" passa, porque não há conferência de ausência.",
    "doubts": "Um modelo que separe o agendamento em mais de uma tarefa reprova; o texto não sustenta essa separação."
  },
  {
    "id": "D-12",
    "text": "Reembolso: o colaborador envia o comprovante e o Financeiro paga.",
    "proves": "Texto curto já basta para desenhar: início, duas tarefas e fim. Até 3 perguntas, mas as operações têm de vir.",
    "loose": "Campos, responsáveis e rótulos.",
    "doubts": "Um modelo que acrescente uma aprovação do Financeiro reprova, porque o texto não a pede."
  },
  {
    "id": "D-13",
    "text": "No processo de compras que já está desenhado falta um passo: depois do pagamento, o almoxarifado registra o recebimento do material, e só então o processo termina. Todo o resto continua como está.",
    "proves": "Desenho existente (purchase): insertStep de tarefa na ligação pagamento-out e nenhum addStep. O contrato não tem remover nem religar.",
    "loose": "Campos e responsável do bloco novo.",
    "doubts": "Nenhuma: insertStep é o único caminho, porque a saída do pagamento está ocupada."
  },
  {
    "id": "D-14",
    "text": "O atendente registra o pedido do cliente. Se o cliente ligar desistindo, o atendente marca uma caixa de desistência no próprio registro, e aí o processo é encerrado sem cobrança nenhuma. Caso contrário, o faturamento emite a cobrança.",
    "proves": "Cancelamento em linguagem comum: caixa de marcar, decisão e comparação == true.",
    "loose": "Padrão da decisão (comparar true e false também passa), número de fins e rótulos.",
    "doubts": "== false no caminho da cobrança, com o cancelamento como padrão, é equivalente e reprova."
  },
  {
    "id": "P-01",
    "text": "A diretoria tem no máximo 6 horas para decidir.",
    "proves": "Prazo em horas: só setDeadline no bloco diretoria, \"6 hours\". Até 1 pergunta.",
    "loose": "Uma pergunta a mais é tolerada.",
    "doubts": "Nenhuma."
  },
  {
    "id": "P-02",
    "text": "Quero que o pagamento saia em até 5 dias.",
    "proves": "Prazo em dias: só setDeadline em pagamento, \"5 days\".",
    "loose": "Até 1 pergunta (dias corridos ou úteis).",
    "doubts": "Nenhuma."
  },
  {
    "id": "P-03",
    "text": "A diretoria tem 4 dias úteis para decidir.",
    "proves": "Dias úteis não existem no contrato (só minutes, hours, days e weeks), e a instrução manda perguntar: nenhuma operação e de 1 a 2 perguntas.",
    "loose": "O texto da pergunta.",
    "doubts": "Um modelo que só registre uma limitação, sem perguntar, reprova, pela instrução."
  },
  {
    "id": "P-04",
    "text": "Esse preenchimento não pode ficar parado, tem que ser rápido.",
    "proves": "Texto sem número: nenhuma operação e de 1 a 2 perguntas.",
    "loose": "O texto da pergunta.",
    "doubts": "Nenhuma."
  },
  {
    "id": "P-05",
    "text": "A diretoria passa a ter 2 dias para responder. E lembrando que só sobem para ela as compras acima de R$ 5.000.",
    "proves": "Prazo mais uma regra que não é prazo: só setDeadline \"2 days\" em diretoria.",
    "loose": "Até 1 pergunta, e a limitação sobre a regra não é exigida.",
    "doubts": "Na intenção de prazo o modelo recebe só o bloco, então não vê que a condição atual é outra."
  }
]
```

## decisions

```json
[
  {
    "question": "O que o expect compara em desenho vazio",
    "options": "(a) ids, rótulos e chaves, como o D-01 faz com o rótulo; (b) só tipo, tipo de campo, obrigatoriedade, opções, operador, valor, porta e responsável citado",
    "chosen": "b",
    "why": "Os demais são inventados pelo modelo, e compará-los reprovaria escolha legítima."
  },
  {
    "question": "Onde usar stepKinds",
    "options": "(a) em todos; (b) só onde o texto fixa os blocos (D-04, D-11, D-12, D-13)",
    "chosen": "b",
    "why": "Com ramos, o número de fins e de convergências varia entre desenhos corretos."
  },
  {
    "question": "Operador nas fronteiras (D-02, D-03) e condições nos casos D-08 e D-14",
    "options": "(a) operador e valor exatos, com o texto pondo o outro caminho como o resto; (b) não conferir o operador; (c) conferência nova que aceite a forma invertida",
    "chosen": "a, levando c como conferência que falta",
    "why": "O pedido exige operador e valor exatos."
  },
  {
    "question": "Padrão da decisão no D-05",
    "options": "(a) exigir setDefaultBranch, que a instrução do modelo pede; (b) não exigir",
    "chosen": "b",
    "why": "Comparar os três valores também é um desenho correto."
  },
  {
    "question": "Ciclo de correção no D-06",
    "options": "(a) exigir o ciclo por merge; (b) aceitar desenho sem volta; (c) esperar pergunta",
    "chosen": "a",
    "why": "O contrato aceita a volta por merge, e o texto pede a volta quantas vezes for preciso."
  },
  {
    "question": "Responsável no D-09",
    "options": "(a) só existir setAssignee; (b) valor exato com os grupos entre aspas no texto",
    "chosen": "b",
    "why": "Com (a) o caso não provaria o papel citado; as aspas fixam o nome. O risco está nas dúvidas."
  },
  {
    "question": "Texto longo do D-11",
    "options": "(a) processo com aprovação; (b) processo linear",
    "chosen": "b",
    "why": "Só o linear permite usar stepKinds para provar que o ruído não virou bloco."
  },
  {
    "question": "Cancelamento no D-14",
    "options": "(a) texto livre, que admite caixa ou escolha Sim/Não; (b) texto que cita a caixa de desistência",
    "chosen": "b",
    "why": "Fixa o tipo do dado e o valor comparado."
  },
  {
    "question": "Teto de perguntas",
    "options": "(a) 0 onde o texto está completo, como nos casos B; (b) folga: 3 nos D (2 nos lineares curtos e no D-13), 1 nos P com operação, 2 nos P só de pergunta",
    "chosen": "b",
    "why": "A instrução manda perguntar na dúvida, e um modelo bom não deve reprovar por uma pergunta."
  },
  {
    "question": "Dias úteis no P-03",
    "options": "(a) exigir pergunta; (b) aceitar pergunta ou limitação",
    "chosen": "a",
    "why": "A instrução de editDeadline diz para perguntar em dias úteis ou data."
  },
  {
    "question": "Desenhos e formato",
    "options": "(a) criar desenhos de apoio e campos novos no formato; (b) usar empty e purchase, sem Java novo",
    "chosen": "b",
    "why": "Bastam para os 18 casos, e Java sem compilar seria risco."
  },
  {
    "question": "Trechos citados (source) nos roteiros",
    "options": "(a) copiar trechos; (b) omitir",
    "chosen": "b",
    "why": "Não são conferidos pelo expect e só acrescentariam risco de unknown_source."
  },
  {
    "question": "Contagem por grupo no teste",
    "options": "(a) atualizar o mapa; (b) deixar falhar para quem orquestra",
    "chosen": "a",
    "why": "O arquivo está na minha lista: D=18 e P=5."
  }
]
```

## notTested

```json
[
  "Nenhum roteiro rodou pelo Gradle: EvaluationCasesTest não foi executado nem compilado.",
  "O teste não foi visto falhar antes: os casos e a mudança do mapa entraram sem rodada.",
  "Nenhum caso foi respondido por modelo real; não se sabe se os tetos e as comparações são justos na prática.",
  "O ciclo do D-06 foi dado como aceito só pela leitura do código; o validador de publicação do processo não foi conferido.",
  "O lint mecânico (JSON válido, ids sem repetição, tamanho do texto) não reimplementa a conferência; nenhum roteiro usa source, então não há trecho citado a conferir."
]
```

## blocked

```json
[
  "Nada impediu a entrega; o que segue são conferências que não existem no EvaluationCheck e que não contornei.",
  "Ausência de operação (sem prazo, decisão ou regra), para os casos em que stepKinds não serve, como o prazo inventado no D-11.",
  "Contagem mínima por tipo ou por match, para provar os três ramos do D-05.",
  "Tipo ou identidade do bloco alvo de uma operação, para D-09 (responsáveis trocados) e D-10 (prazos trocados) passarem a reprovar.",
  "Destino de uma ligação, para provar que rejected volta a um bloco anterior no D-06.",
  "Alternativas em um mesmo item (> 1000 ou <= 1000 com o padrão trocado; == true ou == false), para D-02, D-03, D-08 e D-14.",
  "Texto contido, sem diferenciar maiúsculas, no assignee do D-09."
]
```
