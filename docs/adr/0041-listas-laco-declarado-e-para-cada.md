# ADR 0041: Listas, laço declarado e "para cada" nos processos

- **Status**: Aceito. Ampliado em 23/12/2026, na entrega 12: o grupo de campos que se repete em linhas.
- **Data**: 2026-12-12

## Contexto

O [ADR 0019](./0019-dados-entre-etapas-e-expressoes-em-cel.md) definiu os dados entre etapas com três tipos de valor: número, verdadeiro ou falso e texto, com a data como `AAAA-MM-DD`. O motor guarda só `Double`, `Boolean` e `String` (`RunStepData`), e o contrato `task.decided.v1` recusa lista e objeto como valor. O gatilho de revisão do ADR 0019 já previa "a necessidade de listas".

Duas capacidades pedem mais que isso. A primeira é repetir uma atividade para cada item de uma coleção, com um teto de itens abertos ao mesmo tempo. A segunda é limitar o retrabalho. A validação do `process` aceita uma ligação de volta desde que o ciclo alcance um Fim. O único teto do interpretador é o de 1.000 passos automáticos por avanço (`RunSettle.AUTOMATIC_STEP_LIMIT`), que não conta iterações. Um laço que passa por uma etapa humana não tem limite nenhum, e não existe saída desenhada para quando o retrabalho se esgota.

O motor é o Temporal, com o interpretador puro do `process-graph` usado pela simulação e pelo workflow do `run` ([ADR 0029](./0029-motor-de-execucao-temporal-auto-hospedado.md) e [ADR 0039](./0039-modelagem-simulacao-e-publicacao-de-processos.md)). Por isso, contador, teto e progresso precisam morar no estado puro do interpretador, e não em primitivas do Temporal: a simulação tem de dar o mesmo resultado que a execução.

## Decisão

**Lista é um tipo de campo das etapas, com valores de um tipo simples.** O campo `list` declara `itemType` (`text`, `number` ou `date`) e aceita até 100 itens. Cada item segue a regra do tipo simples: o texto não pode ficar em branco, o número é finito (escrito como número ou como texto decimal) e a data vai como `AAAA-MM-DD`; um item fora do tipo recusa a lista inteira. A lista vazia fica ausente, como o campo sem valor. O valor inicial de uma lista vai à tarefa como lista de textos, como o campo simples mostra. O valor é uma lista JSON nos contratos (`task.decided.v1` e os valores iniciais do `task.dispatched.v1`) e uma `List` de `Double` ou `String` no motor. Não há lista de listas; a lista de objetos existe só no grupo, a seguir.

**O grupo (`group`) é um campo com subcampos, que se repete em linhas.** Ele serve ao formulário que pede várias linhas com os mesmos dados, como os sócios de uma empresa: a lista de valores simples não junta o nome e o documento da mesma pessoa.

- **Subcampos**: o grupo declara `fields`, de 1 a 10 subcampos dos tipos `text`, `number`, `date`, `choice` e `checkbox`, cada um com id, nome, obrigatório, opções e chave. É um nível só: o subcampo não é lista, texto longo, arquivo nem outro grupo, e não tem valor inicial nem regra de exibição. O grupo inteiro pode ter regra de exibição, e a regra de um campo posterior pode ler o grupo.
- **Valor**: uma lista de até 50 linhas, cada uma um objeto. Na decisão, a linha usa o id do subcampo; nos dados da execução e nas expressões, a chave dele, sugerida pelo nome e única dentro do grupo. O subcampo sem valor fica ausente da linha, menos a caixa: sem toque, ela entra como `false`, para a expressão ler toda linha do mesmo jeito. O grupo sem linhas fica ausente, como a lista vazia.
- **Conferência**: o grupo obrigatório pede ao menos uma linha, e o subcampo obrigatório é cobrado em cada linha. O erro diz onde está: "Sócios, linha 2: Documento". A linha em que nada foi preenchido é recusada, e o painel não a envia; a caixa desmarcada, sozinha, não preenche a linha. A leitura das linhas é uma só, na `process-graph`, e o `task` e o interpretador a usam.
- **Expressões**: o grupo é uma lista de linhas, como em `size(etapas.cadastro.socios) > 1` e `etapas.cadastro.socios.exists(s, s.participacao > 50)`. Ler um subcampo que a linha não tem é erro de cálculo, como em todo dado ausente; `has(s.documento)` confere antes.
- **Onde não entra**: na fonte do "para cada", porque o item do contrato é um valor simples; nos campos do próprio "para cada", porque o resultado de cada campo já é uma lista; e nas entradas e saídas de subprocesso, que são valores simples.
- **Teto**: 50 linhas com 10 subcampos são 500 valores, e cada texto da linha aceita até 200 caracteres; o maior é recusado como valor inválido do subcampo. São cerca de 100 KB, um quarto do item de 400 KB em que a projeção grava as etapas da execução.

**As expressões em CEL leem listas.** `etapas.<bloco>.<dado>` pode ser uma lista, e o dialeto aceita `size()`, `in` e as macros `all`, `exists`, `exists_one`, `map` e `filter`, que a biblioteca já traz. Como todo número do dialeto é decimal, o resultado de `size()` também é, e por isso compara com um número escrito (`size(etapas.pedido.itens) > 2`); o acesso por posição (`itens[0]`) não faz parte do dialeto. Uma expressão pode devolver lista só no valor inicial de um campo de lista; entradas e saídas de subprocesso continuam com valores simples. Os casos de `packages/contracts/conformance/expression-cases.json` passam a cobrir lista como dado, `size()` e as macros.

**O retrabalho passa por um bloco Laço (`loop`).** O bloco tem entrada múltipla, o campo obrigatório `maxPasses` (de 1 a 100) e duas saídas: `next` ("Repetir") e `exhausted` ("Limite atingido"). Cada chegada de uma ficha conta uma passagem. Até `maxPasses`, a ficha segue por `next`; na chegada seguinte, segue por `exhausted`, e o contador do bloco volta a zero. Quando a ficha passa por um Laço, os contadores dos Laços que ficam dentro do ciclo dele também voltam a zero, para um laço interno recomeçar a cada volta do externo. "Dentro do ciclo" segue a definição de laço natural dos compiladores: a volta é a ligação que chega ao Laço vindo de uma etapa que o Início só alcança passando por ele, e o ciclo são as etapas que chegam à volta sem passar pelo Laço; assim o externo contém o interno, e não o contrário. Reentrar num subprocesso zera os Laços de dentro. O contador mora no estado da execução, por nível do grafo, e o andamento (`progress`, passagens feitas e máximo) aparece na simulação e no estado das etapas da execução enquanto o Laço conta. Um Laço sem máximo válido só existe em rascunho, e a simulação o trata como máximo zero.

**A publicação recusa o ciclo sem Laço.** A regra `undeclared-loop` (erro) aponta a ligação que fecha um ciclo em que nenhum nó é um Laço: com os Laços fora do fluxo, uma busca em profundidade a partir do Início, na ordem do desenho, acha a ligação que volta a uma etapa do caminho aberto. Quando o destino da ligação é uma Convergência, a mensagem sugere trocá-la por um Laço. As versões já publicadas são imutáveis e seguem executáveis; o teto de 1.000 passos automáticos continua valendo para elas e para o laço sem etapa que espere.

**O "para cada" (`for-each`) abre uma atividade por item.** O bloco lê a lista de um dado (`source`, o caminho `etapas.<bloco>.<dado>` de um campo de lista de uma etapa anterior), abre no máximo `maxConcurrency` itens ao mesmo tempo (de 1 a 10) e declara os campos do resultado de cada item, como a tarefa automatizada, sem campo de lista entre eles (regra `for-each-list-field`); a saída é a única do bloco, `out`. Como a tarefa automatizada, ele não tem responsável nem prazo: qualquer membro com a permissão conclui um item. O estado (a lista, o próximo item, as fichas abertas com o índice e os valores de cada item) mora no estado da execução, pelo endereço do bloco; no rascunho simulado, um teto inválido vale 1. Até a entrega dos workers, uma pessoa conclui cada item, como acontece hoje com a tarefa automatizada. Cada item tem uma ficha e uma ativação próprias. A ativação, o `task.dispatched.v1` (`nodeKind` `for-each` e o campo opcional `item`), a tarefa do `task` e o `GET .../runs/{runId}` levam o índice (a partir de zero) e o valor do item. Quando um item termina, o seguinte da fila abre. Quando todos terminam, o bloco sai pela saída única. Lista vazia ou ausente sai direto.

**O resultado do "para cada" é uma lista por campo.** `etapas.<bloco>.<campo>` é a lista dos valores daquele campo em cada item, na ordem da fonte, e um item sem valor deixa `null` na posição dele; o campo que nenhum item preencheu fica ausente. Isso amplia a regra do ADR 0019 ("campo sem valor fica ausente") só dentro do resultado do "para cada", para manter as posições alinhadas. No campo de arquivo ([ADR 0053](./0053-arquivos-do-formulario-no-s3.md)), cada posição guarda a referência do arquivo do item, e a expressão lê os nomes.

Alternativas que ficaram de fora:

- **Uma lista simples por subcampo, alinhada pela posição, no lugar do grupo**: o contrato não mudaria, mas quem lê a expressão, o histórico ou o erro teria de juntar as listas, e uma linha sem um dos valores desalinharia as demais.
- **Grupo dentro de grupo**: cada nível multiplica o teto e pede uma tela de tabela dentro de tabela.
- **Grupo como texto JSON num campo de texto longo**: nada confere o conteúdo, e a expressão não o lê.
- **Ligação de volta aceita, com limite padrão de 1.000**: exigiria o contador novo de qualquer jeito, sem uma saída desenhada para o esgotamento, e o limite ficaria implícito.
- **Laço como marca na ligação, e não como bloco**: o editor lê as ligações por lista branca e perderia a configuração; o bloco cabe no catálogo, na validação por nó e no diagrama sem modelo novo.
- **"Para cada" com um subprocesso por item**: exigiria endereço de etapa por item no interpretador, na projeção, no diagrama e no painel.
- **Teto com primitivas do Temporal (`Async`, workflow filho)**: a simulação, que usa o mesmo interpretador puro, deixaria de reproduzir a execução.

## Consequências

- **Ganhos**:
  - Retrabalho sempre limitado, com o caminho do esgotamento desenhado no processo.
  - Coleção processada com teto de concorrência, simulada e executada pelo mesmo código.
  - Expressões que contam, filtram e conferem listas.
- **Custos e riscos**:
  - Desenhos com ciclo sem Laço deixam de publicar até receberem o bloco. Os dados locais podem ser recriados, e as fixtures de teste com ciclo mudam junto com a regra.
  - O tipo de campo está repetido em enums do `process-graph`, do `run` e do `task`, em dois esquemas de evento, no OpenAPI do `task` e no painel. Um tipo novo muda todos esses lugares de uma vez.
  - A projeção da execução reenvia todo o `data` a cada passo e grava `steps` e `activations` no mesmo item do DynamoDB (400 KB). Os tetos de 100 itens por lista e de 10 itens abertos mantêm o "para cada" longe do limite de 2 MB por payload e de 2.000 ações pendentes do Temporal.
  - O catálogo de nós passa à versão 3, com 20 tipos (a versão 4 vem com os campos de vencimento da tarefa e os demais do [ADR 0043](./0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)); os testes que conferem a cobertura dos tipos e os históricos gravados para o replay crescem junto.
- **Gatilho de revisão**: os workers da entrega 07 passarem a concluir a atividade de cada item; a necessidade de um corpo com várias etapas por item; uma lista que passe de 100 itens; ou um grupo que passe de 50 linhas, peça subcampo condicional ou precise ser a fonte de um "para cada".

## Adendo (25/12/2026): borda no "para cada"

Na semântica 5, o "para cada" é uma atividade só para as bordas dele, e não uma por item ([ADR 0060](./0060-eventos-de-borda.md)). O bloco continua sem prazo por item.

- **Relógio**: a borda de tempo conta desde que o bloco começa. O relógio fica com o item aberto mais antigo e passa ao seguinte quando ele termina, sem recomeçar.
- **Interrupção**: a borda que interrompe retira todos os itens abertos, não abre os que faltavam e segue uma vez pelo caminho dela. O fato `run.boundary-triggered.v1` diz quantos itens abertos o disparo por tempo cancelou.
- **Sem interromper**: a borda abre um caminho a mais, uma vez por disparo, e os itens seguem.
- **Conclusão**: o bloco que termina para os relógios das bordas, e nenhuma dispara depois.
