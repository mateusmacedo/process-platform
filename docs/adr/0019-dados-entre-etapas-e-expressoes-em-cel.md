# ADR 0019: Dados entre etapas e expressões em CEL

- **Status**: Aceito; revisto em 11/12/2026, na entrega 03: as expressões são conferidas e avaliadas só no backend, e o painel deixou de ter o adaptador CEL. Ampliado pelo [ADR 0041](./0041-listas-laco-declarado-e-para-cada.md): campo de lista, grupo de campos em linhas, listas nas expressões e o resultado do "para cada". Revisto em 22/12/2026, na entrega 12: a regra de exibição de um campo, e só ela, é avaliada também no painel. Ampliado pelo [ADR 0053](./0053-arquivos-do-formulario-no-s3.md): de um campo de arquivo, as expressões e as regras leem só o nome.
- **Data**: 2026-11-28

## Contexto

Até aqui, nenhuma etapa de um processo lia o que outra produziu. Os valores preenchidos ficavam só na trilha da execução, como rótulo e texto, e a trilha tem limite de 300 entradas. A condição de um ramo era um texto livre que ninguém calculava, e toda decisão dependia de uma pessoa. Tarefa automatizada e subprocesso descreviam entradas e saídas em texto.

O objetivo é o de uma ferramenta de fluxo como o Node-RED: o resultado de uma etapa vira entrada das seguintes. No Node-RED isso é feito por uma mensagem única e aberta (`msg`), que cada nó lê e altera. O modelo é simples, mas tem custos conhecidos: os nomes colidem na mesma mensagem, não há contrato entre os nós, e quem cria um objeto novo apaga o que veio antes. Os processos do painel têm etapas humanas, duram dias e precisam de trilha, o que pede um dado com dono e tipo.

A linguagem das expressões precisa rodar no backend, que no repositório tem serviços em Java e Go ([ADR 0027](./0027-linguagens-do-backend-de-processos.md)). Ela não pode travar a tela nem ler nada além dos dados passados, porque quem escreve a expressão é a pessoa que desenha o processo.

## Decisão

**Cada etapa guarda o que produziu na execução, pelo endereço dela.** A execução, no serviço `run`, guarda um mapa do endereço da etapa para os valores dela, fora da linha do tempo. Os valores têm o tipo do campo: número, verdadeiro ou falso, e texto (a data vai como `AAAA-MM-DD`). O campo sem valor fica ausente, nunca nulo. A etapa que roda de novo substitui o que tinha deixado. Caminhos em paralelo não precisam juntar nada, porque cada etapa grava no próprio endereço.

**Etapas e campos têm uma chave estável.** A expressão lê `etapas.<chave do bloco>.<chave do dado>`. A chave é a escrita no editor ou, sem ela, a sugerida pelo nome (sem acento, em minúsculas, com `_`). O roteiro publicado leva a chave já resolvida. Toda etapa que escolhe um caminho oferece `saida`, e a aprovação oferece também `parecer`; por isso um campo não pode usar essas duas chaves.

**O dado que veio na carga de um evento pode ser um objeto ou uma lista** ([ADR 0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md)). A expressão lê por dentro do objeto, `etapas.<chave do bloco>.<chave do dado>.<campo>`, e a validação confere o caminho pela estrutura declarada. O caminho para na lista, que se lê com as macros `map`, `filter`, `exists` e `all`. Para lançar um objeto, a expressão o monta como mapa: `{'nome': etapas.pedido.nome}`.

**As expressões são escritas em CEL (Common Expression Language).** Quem confere e avalia é o backend: o painel guarda a expressão como texto no desenho e mostra os problemas que a validação do `process` aponta. A única expressão que o painel avalia é a regra de exibição de um campo, descrita abaixo. A porta `ExpressionEngine` mora na lib `process-graph`, ao lado do interpretador, e o adaptador `CelExpressionEngine` na lib `process-cel` (pacote `dev.processplatform.process.cel`), com `dev.cel:cel` 0.13.1, usados pelo `process` na simulação e pelo `run` na execução, a implementação de referência do CEL em Java. A linguagem não tem laço nem acesso ao ambiente.

Regras do dialeto, que o adaptador aplica:

- Só existem os grupos `etapas` e, dentro de um subprocesso, `entrada`. No valor inicial dos campos de um bloco que repete existe também o grupo `repeticao` ([ADR 0041](./0041-listas-laco-declarado-e-para-cada.md)). A regra de exibição de um campo lê só o grupo `formulario`, e a expressão que tira da mensagem o valor de uma chave de correlação, só o grupo `mensagem`, a carga dela; nenhum dos dois existe nas outras expressões. O vínculo que liga a chave aos dados do processo lê só o grupo `etapas`. As expressões que dizem quem recebe uma tarefa leem também o grupo `execucao`, com um dado só, `iniciadaPor`: o id da pessoa que iniciou a execução, que falta quando um sistema a iniciou.
- Todo número inteiro escrito na expressão é tratado como decimal. Os números dos campos são decimais, e o CEL não mistura inteiro com decimal numa conta: sem essa regra, `valor * 2` falharia.
- Comparar um campo de escolha com um texto que não está entre as opções dele não publica (`choice-option`): a condição nunca seria atendida.
- Data é texto `AAAA-MM-DD` e compara como texto.

**Onde as expressões entram:**

| Lugar                                       | O que a expressão faz                                                                                                                                                                                                                                      |
| ------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Decisão e decisão inclusiva                 | Com "Decidir sozinho pelas condições" marcado, o motor segue pelo ramo cuja condição for atendida                                                                                                                                                          |
| Campo de uma etapa                          | Calcula o valor com que o campo começa; a pessoa pode alterar                                                                                                                                                                                              |
| Exibição de um campo                        | Diz se o campo aparece, conforme o que a pessoa já respondeu no mesmo formulário                                                                                                                                                                           |
| Subprocesso                                 | Entradas calculadas com os dados do canvas de fora; saídas calculadas com os de dentro e lidas fora como dado do bloco                                                                                                                                     |
| Propriedade de correlação                   | Tira da carga de cada mensagem o valor que diz de qual execução ela é ([ADR 0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md))                                                                                                                  |
| Vínculo da chave de correlação (`dataPath`) | Calcula, com os dados das etapas (`etapas`) do processo que declara a chave, o valor que a mensagem precisa ter para ser desta execução; é refeito a cada passo ([ADR 0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md))                        |
| Tarefa humana e aprovação                   | Calculam o assunto (texto, até 200 caracteres) e a prioridade (inteiro de 0 a 10) com que a tarefa abre; o que não se calcula fica no padrão, com uma linha `WARN` no worker                                                                               |
| Candidato da tarefa                         | Diz quem recebe a tarefa (um texto ou uma lista de textos, até 20 de até 320 caracteres) e a pessoa cuja unidade recorta o candidato (um texto); o que não serve não acrescenta ninguém ([ADR 0058](./0058-diretorio-do-espaco-e-candidatos-da-tarefa.md)) |
| Script                                      | Calcula, com os dados das etapas anteriores, o mapa com os resultados que o bloco declara, sem pessoa e sem outro sistema                                                                                                                                  |

**Um campo pode ter uma regra de exibição (`visibleWhen`).** Ela vale nos blocos em que uma pessoa preenche campos e lê as respostas em andamento como `formulario.<chave do campo>`, que ainda não são dados gravados de uma etapa:

- A regra só lê campos que vêm **antes** dela no mesmo formulário. Não existe círculo, e uma passada na ordem da lista resolve todos os campos. A validação aponta a regra que cita o próprio campo, um campo posterior ou um que não existe, e o processo não publica.
- Num grupo que se repete, a regra de um subcampo vale linha a linha. Ela lê os campos do formulário que vêm antes do grupo, como `formulario.<chave do campo>`, e os subcampos anteriores da mesma linha, como `linha.<chave do subcampo>`. Ela não lê o próprio grupo.
- O campo aparece só quando a regra resulta em verdadeiro. Resposta que falta, resultado de outro tipo ou erro de cálculo ocultam o campo. A resposta de um campo oculto conta como ausente, e a caixa não marcada conta como falso.
- Campo oculto não é cobrado, mesmo obrigatório, e o valor dele não é gravado. Valor enviado para um campo oculto é descartado, sem recusa.
- Quem confere é o backend: o `task` ao concluir a tarefa e o interpretador ao receber a decisão, com o mesmo código da `process-graph`. O interpretador é o mesmo na execução, na simulação, na resolução de um incidente e na migração entre versões.
- O painel avalia a mesma regra enquanto a pessoa preenche, com `@bufbuild/cel` atrás de uma porta em `src/shared/process`. Uma ida ao servidor a cada tecla deixaria o campo aparecer com atraso, e o resultado do painel nunca substitui a conferência do backend.
- A regra tem até 500 caracteres e 10.000 voltas de laço, com o mesmo teto no backend e no painel. A que passa dele oculta o campo.
- A regra aceita menos da linguagem do que as outras expressões: comparações, `&&`, `||`, `!`, a condicional `? :`, `+`, `-`, `*`, `/`, `in`, `size`, `contains`, `startsWith`, `endsWith`, `matches`, `has` e as macros de lista (`all`, `exists`, `exists_one`, `filter` e `map`). Conversão de tipo (`string(10)`), item pela posição (`itens[0]`) e o resto dão resultados diferentes nas bibliotecas do painel e do backend: a validação os aponta, e a regra que os usa oculta o campo nos dois lados. Os casos comuns de `form-visibility-cases.json` provam a lista.
- O valor de um campo oculto que chega na resolução de um incidente fica no registro do pedido, com o que a pessoa enviou, e não entra nos dados da etapa. O painel não o envia.
- A regra não lê etapas anteriores: esses dados não vão para a tarefa, e levá-los poria no navegador o que a pessoa talvez não possa ver. Quem precisa de um deles o traz pelo valor inicial de um campo anterior.
- O formulário leva a chave dos campos e a regra no `task.dispatched.v1` só quando tem alguma regra. O desenho e o resumo da versão também só ganham a propriedade quando ela existe, e o que já foi publicado segue igual, sem mudar a semântica nem o catálogo.

**O bloco Script calcula sem pessoa e sem outro sistema** (`script-task`, a Script Task do BPMN 2.0). O script é uma expressão CEL no mesmo dialeto, que devolve um mapa: `{"total": etapas.pedido.valor * 1.1}`.

- O formato gravado no desenho é `text/x-cel`, o único que a plataforma executa. Formato diferente não publica.
- Os resultados são os campos que o bloco declara (texto, número, data, escolha ou caixa de seleção), e as etapas seguintes os leem em `etapas.<bloco>.<chave>`. O script precisa devolver todos, e só eles, no tipo declarado: um número escrito como texto é erro. A validação confere as chaves que o script escreve; as que um cálculo monta só se conhecem na execução.
- `cel.bind(nome, valor, expressão)` dá nome a um valor usado mais de uma vez. Só o script o aceita.
- O script tem até 4.000 caracteres e 10.000 voltas de laço, e nenhum valor no meio do cálculo passa de 100.000 caracteres ou itens. O terceiro teto existe porque `cel.bind` repetido dobra um texto a cada linha sem dar nenhuma volta, e o worker é de todos os espaços.
- Roda no próprio interpretador, quando a ficha chega, e não numa atividade: a expressão não faz I/O nem lê relógio, então a simulação, a execução e a reprodução do histórico chegam ao mesmo resultado.
- A falha lança o erro `script_error`, que a borda de erro da etapa ou de um escopo acima captura. Sem captura, a etapa para num incidente, e a pessoa repete, segue sem os valores ou informa os resultados ([ADR 0043](./0043-controle-da-execucao-sinais-pausa-incidentes-e-execucoes-filhas.md)). O motivo nunca traz um valor dos dados.

**Quando uma regra não decide, a escolha fica com uma pessoa.** Se nenhuma condição é atendida e não há caminho padrão, ou se uma condição não pode ser calculada, a ficha para na decisão, e o motivo vai para a trilha. Seguir por um caminho qualquer esconderia o erro; travar pararia o processo.

**Tarefa automatizada e envio de mensagem declaram os campos do resultado.** Por enquanto uma pessoa os preenche ao concluir a etapa. O executor de verdade é do backend e vai entregar o resultado pela mesma ação: a partir da semântica 3, o `activity-worker` ([ADR 0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md)).

Alternativas que ficaram de fora:

- **Mensagem única, como no Node-RED**: colisão de nomes e nenhum contrato entre etapas.
- **JSONata**: é a linguagem do Node-RED, mas permite laço sem fim, teve falhas críticas de execução de código em 2026 e a versão oficial em Go está parada desde 2021.
- **JavaScript no bloco Script**: é o que outras ferramentas oferecem, mas pede um ambiente isolado para o código de cada espaço, e o resultado de um código com relógio ou rede não se reproduz no histórico do Temporal.
- **Regras próprias, só por menus**: sem dependência, mas sem cálculo nem montagem de texto, e cada recurso novo seria código nosso em três linguagens.
- **`@marcbachmann/cel-js`**: mesma linguagem, com um terço do tamanho, mas com mais divergências relatadas em relação à especificação. Fica como troca possível, atrás da mesma porta.
- **`org.projectnessie.cel` 0.8.0 (Java)**: outra implementação do CEL; ficou a `dev.cel:cel`, a de referência. Também é uma troca possível, atrás da mesma porta.

## Consequências

- **Ganhos**: decisão automática, valor inicial, exibição de campo conforme a resposta e subprocesso com entradas e saídas. Na execução, o valor inicial calculado chega à tarefa no `task.dispatched.v1` (`initialValues`) e preenche a janela de decisão, e os dados das etapas voltam no `GET .../runs/{runId}` (`data`), que a seção do cartão lista. O editor mostra o erro de escrita e o dado que não existe, que a validação do `process` aponta, antes de publicar.
- **Custos e riscos**:
  - O adaptador não confere tipos antes de calcular: o `check` confere só a escrita e lista os dados lidos, e o tipo que não combina aparece quando a expressão roda.
  - O adaptador do Java usa a `dev.cel:cel` 0.13.1 porque a 0.14 e a 0.15 falham na carga com `ProtobufRuntimeVersionException` contra o protobuf 4.35.0 que o BOM do Quarkus 3.40 impõe; subir o Quarkus pede conferir se a versão nova da biblioteca volta a carregar. A biblioteca traz o protobuf, o Guava, o RE2/J e o runtime do ANTLR como dependências.
  - `has(etapas.x.dado)` devolve falso para valor nulo nessa biblioteca, diferente da especificação. Como campo vazio fica ausente, o caso não ocorre.
  - Os casos de `packages/contracts/conformance/expression-cases.json` (a expressão, os dados e o resultado esperado) são rodados pelo JUnit contra o adaptador do Java. O Go entra na mesma conferência quando um worker avaliar expressões.
  - A regra de exibição tem duas implementações, em Java e em TypeScript. Os casos de `packages/contracts/conformance/form-visibility-cases.json` vão das respostas cruas aos campos visíveis e aos valores mantidos, e os dois lados rodam todos, porque o risco de divergência está na leitura dos valores, e não só na linguagem.
  - O painel volta a ter uma biblioteca de CEL, carregada só quando o formulário tem regra.
  - Renomear um bloco ou campo sem chave escrita muda a chave sugerida. O editor aponta a expressão que ficou sem o dado; escolher o dado no construtor ou copiá-lo de "Dados disponíveis" grava a chave e evita isso.
- **Gatilho de revisão**: o primeiro worker em Go que avaliar expressões (com os casos de conformidade para as duas implementações), ou a necessidade de listas e datas com fuso nas expressões.
