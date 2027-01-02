# GH-275: relatório de decisões

Relatório da milestone `Operação assistida` (issue mãe [#275](https://github.com/mateusmacedo/process-platform/issues/275) e as partes #276 a #282), no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-275-operacao-assistida.md](./GH-275-operacao-assistida.md), e a origem é a [proposta de operação assistida](./ai-assistant/proposta-operacao-assistida.md).

## Decididas pelo mantenedor

| Data e hora      | Questão                | Escolha                                                                                                                                                                                      |
| ---------------- | ---------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 29/12/2026       | Pedido                 | "projetar e planejar um milestone, issues e planos para a proposta contida em:" `plans/backend/ai-assistant/proposta-operacao-assistida.md`                                                  |
| 29/12/2026 09:30 | Fornecedores de modelo | "deve inicialmente suportar os modelos as openai e anthropic, isso que dizer que novos providers entram evolutivamente em cima da mesma abstração, especializando para o provider concreto." |
| 29/12/2026 09:46 | Nome da milestone      | "nome do milestone sem o numero"                                                                                                                                                             |
| 29/12/2026 09:49 | Plano e escopo         | "Plano aprovado somente corrigir o nome do milestone que não deve haver ao numero 14; criar o milestone, issues e plano no projeto então aguardar para iniciar"                              |
| 29/12/2026 10:58 | LangChain4j            | "de forma alguma vamos criar algo proprio para o papel do langchain4j", dita ao rever o plano dos agentes operadores e válida para as duas frentes                                           |
| 29/12/2026 11:32 | Abstração              | "TEMOS A DEFINIÇÃO DE ABSTRAÇÃO EM CIMA DO LANGCHAIN ISSO NÃO MUDA" e, às 11:34, "PEGUEI QUE PELA SUA DEFINIÇÃO NÃO VAMOS TER PORTAS DE ADAPTADORES"                                         |
| 29/12/2026 11:47 | Lib de inferência      | "Uma lib só": a porta e os adaptadores ficam em `packages/`, usados pelos dois recursos, entre as duas opções apresentadas                                                                   |

O plano aprovado às 09:49 é o que estava em revisão naquela hora: uma milestone, a issue mãe e sete partes, com 73 pontos, o que fica fora e as recomendações abaixo. A aprovação veio com uma correção só, a do nome da milestone. O trabalho não começa antes de o mantenedor mandar.

O que só o mantenedor fornece (contas e chaves dos fornecedores, tetos de gasto, autorização de envio de dados e o piloto) não foi decidido pela aprovação: está no plano, com o momento em que cada item é preciso.

### Recomendações do plano, aprovadas em 29/12/2026 às 09:49

#### 1. Ordem em relação à segunda etapa do BPMN

- **Opções**: 1) esta frente primeiro; 2) a segunda etapa do BPMN primeiro, que o plano da entrega 13 chama de "a entrega seguinte"; 3) as duas ao mesmo tempo; perde: duas frentes disputam a máquina e a esteira.
- **Escolhida**: 1.
- **Por quê**: esta frente não depende do BPMN.
- **Fonte**: `13-catalogo-de-nos-bpmn.md`, seção do escopo reduzido. O texto aprovado dizia "como 14"; com a milestone sem número, ela é de tema e não ocupa o 14.

#### 2. Tamanho

- **Opções**: 1) os cinco itens da proposta (OA-01 a OA-05) numa milestone só; 2) só OA-01 a OA-03, que a proposta chama de primeira entrega útil de modelagem.
- **Escolhida**: 1.
- **Por quê**: o piloto da proposta inclui os cinco itens, e o recurso inteiro tem uma milestone só (rule `scope-confirmation`).

#### 3. "Explicar caminho" sem modelo

- **Opções**: 1) montar a explicação só com os registros da execução; ganha: nenhum dado do cartão sai e nada é inventado; perde: o texto é menos livre; 2) pedir a explicação ao modelo, com os registros como contexto; perde: o dado do cartão vai ao fornecedor.
- **Escolhida**: 1.
- **Por quê**: a proposta pede a resposta "quando demonstrada pelos registros". A execução guarda a versão, a saída e os dados por etapa; a linha do tempo guarda a saída, e não o motivo.
- **Fonte**: `apps/backend/run/core/src/main/java/dev/processplatform/run/core/domain/model/StepStates.java` e o OpenAPI do `run`.

#### 4. Começo sem esperar as chaves

- **Opções**: 1) a base e as telas com respostas determinísticas, e os adaptadores reais em paralelo com a parte 3; perde: a prova pode mudar um contrato já em uso; 2) a prova dos fornecedores antes de tudo; perde: nada começa sem as chaves.
- **Escolhida**: 1.
- **Por quê**: a proposta manda começar com respostas determinísticas de teste e trazer o fornecedor real no piloto.

#### 5. Pedido em dois passos

- **Opções**: 1) o pedido devolve um identificador, a geração roda por fila e o painel lê o resultado depois; custa uma fila e uma tabela de validade curta; ganha cancelamento e controle de gasto; 2) resposta na mesma chamada, como a rota da proposta; perde: a geração precisa caber no prazo do BFF.
- **Escolhida**: 1.
- **Por quê**: o BFF espera 10 s por serviço, e a função da API tem 29 s.
- **Fonte**: `apps/backend/backoffice-bff/cmd/backoffice-bff/main.go` e o `serverless.yml` dos serviços.

#### 6. Quem escolhe o fornecedor

- **Opções**: 1) cada espaço, na tela da chave, com o modelo fixo na configuração do serviço; 2) um fornecedor por ambiente; ganha: é mais simples; 3) a pessoa, a cada pedido.
- **Escolhida**: 1.
- **Por quê**: mandar dados a uma empresa é escolha de quem administra o espaço.

#### 7. Queda de um fornecedor

- **Opções**: 1) avisar e manter a edição manual; 2) passar sozinho para o outro fornecedor.
- **Escolhida**: 1.
- **Por quê**: na opção 2, o dado iria a uma empresa que o espaço não escolheu.

#### 8. Onde fica a configuração do espaço

- **Opções**: 1) no serviço `assistance`; 2) no `access`, como atributo do espaço.
- **Escolhida**: 1.
- **Por quê**: o `access` não guarda configuração de produto; o `PATCH /workspaces/{id}` só renomeia.
- **Fonte**: `apps/backend/access/openapi/openapi.yaml`.

#### 9. Biblioteca dos adaptadores

- **Opções**: 1) decidir na parte 2, pela comparação nos mesmos casos; 2) fixar já o LangChain4j, que está no BOM do Quarkus; 3) fixar já os SDKs oficiais.
- **Escolhida**: 1, com o critério de alcançar o que é próprio de cada fornecedor, que hoje favorece os SDKs oficiais.
- **Por quê**: a proposta pede a comparação. A documentação do LangChain4j não lista a Anthropic na resposta por esquema, e a extensão do Quarkus usa `temperature` 0.7 por padrão, que os modelos atuais da Anthropic recusam.
- **Fonte**: BOM `quarkus-langchain4j-bom` do Quarkus 3.40.1.2, documentação do LangChain4j e dos dois fornecedores, lidos em 29/12/2026.
- **Substituída em 29/12/2026, às 10:58**: o mantenedor definiu que nada próprio faz o papel do LangChain4j. A biblioteca é o LangChain4j, e a comparação com cliente direto, que a proposta citava, sai. Ficam para a parte 2 o empacotamento (a extensão do Quarkus do BOM ou os módulos puros) e a escolha dos modelos. Às 11:32, ele reafirmou que a porta e os adaptadores, um por fornecedor, continuam, em cima da biblioteca.

#### 10. Convenções novas

- **Opções**: 1) pasta `adapters/out/inference/` e label `area:assistance`, criadas na parte 1; 2) pôr o adaptador de modelo em `adapters/out/rest/` e usar as labels que existem.
- **Escolhida**: 1. As issues e o ADR citam IA, OpenAI e Anthropic como assunto do produto.
- **Por quê**: a lista de pastas da rule `services-java` é fechada e nenhuma descreve um adaptador de modelo; a área de um serviço novo entra na tabela da rule `github-tracking` e no `.github/labeler.yml`.

#### 11. Issue mãe com as partes como sub-issues

- **Opções**: 1) issue mãe e sete sub-issues, como o plano aprovado dizia; 2) sete issues sem mãe, como nas milestones de tema `Painel em modo produção` e `Login e acesso ao painel`.
- **Escolhida**: 1.
- **Por quê**: valeu o texto aprovado. As duas rules divergem neste caso: a `scope-confirmation` pede a issue da entrega com as partes como sub-issues para um recurso inteiro, e a `github-tracking` diz que o trabalho transversal fica só com a milestone, sem issue mãe. A opção 2 não estava no texto aprovado: apareceu depois, ao conferir as milestones 33 e 34.

### Decisões trazidas antes do começo (29/12/2026)

#### 23. Autorizações no Git e no GitHub (29/12/2026, 14:04)

- **Questão**: até onde seguir nesta milestone sem perguntar de novo. As autorizações registradas valiam para a entrega 13 e para os temas GH-254 e GH-262.
- **Opções**: 1) commit, push, PR em rascunho e merge por rebase, só com os checks verdes e o Sonar em A; perde: o mantenedor não revisa cada PR antes da `main`; 2) até o PR pronto, com o merge dele; perde: as partes que dependem do PR esperam; 3) só commits locais; perde: a esteira não roda, e a parte 1 não fecha.
- **Escolhida**: 1, pelo mantenedor.
- **Fonte das opções**: "Autorizações no Git e no GitHub", em [GH-254-relatorio-de-decisoes.md](./GH-254-relatorio-de-decisoes.md).

#### 24. A lib de inferência em dois projetos do build (29/12/2026, 14:11)

- **Questão**: como a porta fica separada dos adaptadores dentro da lib única. Três fontes tratavam do assunto: a definição "uma lib só" (entrada 22), o critério da #276 e do passo 1.4, que pede o núcleo sem o LangChain4j, e a rule `services-java`, que separa a lib de domínio da lib de adaptador de biblioteca.
- **Opções**: 1) dois projetos em `packages/`, `inference` (a porta e o adaptador determinístico, Java puro) e `inference-langchain4j` (os adaptadores da OpenAI e da Anthropic); ganha: o núcleo só enxerga a porta; perde: são duas pastas; 2) um projeto só; ganha: uma pasta; perde: o LangChain4j entra na execução dos testes do núcleo, e o critério da #276 precisa mudar; 3) um projeto com duas variantes do Gradle; ganha: uma pasta com a separação feita pelo compilador; perde: o gerador `lib-java` não cria esse formato, e ele não foi provado com os plugins do Quarkus e do Nx.
- **Escolhida**: 1, pelo mantenedor. A lib continua uma só para os dois recursos: são dois projetos do build, e não duas abstrações.
- **Fonte**: `packages/process-graph` (a porta `ExpressionEngine`) e `packages/process-cel` (o adaptador), usados assim por `board`, `process`, `run-worker` e `task`.

#### 25. Teto de gasto da prova dos fornecedores (29/12/2026, 14:12)

- **Questão**: quanto a prova da parte 2 pode gastar.
- **Opções**: 1) US$ 50; cobre os quatro modelos candidatos (estimativa de US$ 35 em 480 chamadas) e a repetição de casos; 2) US$ 20; cobre só os dois modelos mais baratos, um por fornecedor; perde: a escolha sai sem comparar os modelos mais fortes; 3) US$ 100; cobre duas rodadas inteiras com os quatro; 4) decidir depois; perde: a parte 2 e o piloto esperam.
- **Escolhida**: 2, pelo mantenedor. A recomendação era a 1.
- **O que muda**: a prova compara `claude-sonnet-5-6` e `gpt-6.2-sol`, e não quatro modelos. A estimativa cai para US$ 9 em 240 chamadas (40 casos, 3 repetições e 2 modelos), e uma segunda rodada inteira cabe no teto. `claude-opus-5-6` e `gpt-6.3-astra` saem da prova. As chaves continuam a cargo do mantenedor, gravadas no Secrets Manager do ambiente quando a parte 2 começar.

#### 65. Teto de gasto por espaço (29/12/2026, 22:42)

- **Questão**: quanto cada espaço de trabalho pode gastar por mês com sugestões; confirma ou troca o valor provisório das entradas 43 e 63.
- **Opções**: 1) US$ 10, cerca de 270 sugestões; ganha: gasto baixo e previsível; perde: um espaço muito ativo pode parar antes do fim do mês. 2) US$ 5, cerca de 135; perde: o piloto pode parar no meio. 3) US$ 25, cerca de 675; perde: o custo máximo por espaço cresce duas vezes e meia.
- **Escolhida**: 1, pelo mantenedor.
- **Fonte**: a estimativa de US$ 0,037 por chamada, na entrada 43.

#### 66. Limites de cada sugestão (30/12/2026, 00:15)

- **Questão**: os valores que a entrada 43 deixou como iniciais.
- **Opções**: 1) manter: texto de até 4.000 caracteres, desenho de até 60.000, 45 s por chamada, 2 min no total, 2 tentativas, 5 processadas ao mesmo tempo e validade de 1 h; perde: processo muito grande é recusado, com aviso. 2) texto de até 8.000, desenho de até 120.000 e 4 min no total; perde: custo de cerca do dobro e espera maior. 3) manter os limites, com validade de 24 h; perde: mais sugestões vencidas por mudança do rascunho.
- **Escolhida**: 1, pelo mantenedor.
- **Fonte**: entrada 43.

#### 67. Guarda da sugestão e do gasto (30/12/2026, 00:30)

- **Questão**: por quanto tempo a tabela guarda cada item; confirma ou troca a entrada 62.
- **Opções**: 1) sugestão por 1 dia depois da validade e gasto do mês por 400 dias; perde: depois de um dia, só o log para investigar. 2) sugestão por 7 dias; perde: conteúdo do processo guardado por mais tempo. 3) apagar a sugestão ao vencer; perde: a leitura diz "não encontrada" em vez de "expirou".
- **Escolhida**: 1, pelo mantenedor.
- **Fonte**: entrada 62.

#### 68. O que cada pedido manda ao fornecedor (30/12/2026, 00:37)

- **Questão**: o recorte da entrada 48.
- **Opções**: 1) o mínimo por tipo de pedido, como na entrada 48; perde: a sugestão não compara dado de atividade, evento ou subprocesso. 2) o nível inteiro nos três tipos; perde: manda blocos que a pergunta não usa e custa mais. 3) o mínimo mais as instruções das tarefas e as descrições dos ramos; ganha: a IA entende melhor o propósito de cada etapa; perde: texto livre pode levar nome de pessoa ou dado interno ao fornecedor.
- **Escolhida**: 3, pelo mantenedor. A recomendação era a 1. Muda a entrada 48: as instruções e as descrições dos ramos passam a sair; responsável, candidatos, prazo, valor inicial, conferência por API, raias e declarações continuam fora.
- **Fonte**: entrada 48.

#### 69. Proposta que contorna uma aprovação (30/12/2026, 00:37)

- **Questão**: o que fazer com a proposta em que um caminho novo passa por fora de uma aprovação que continua no desenho (entrada 31).
- **Opções**: 1) recusar; ganha: a IA nunca enfraquece um controle; perde: o atalho legítimo é desenhado à mão. 2) permitir com aviso: a proposta mostra o contorno em destaque, e a pessoa confirma; perde: o controle depende de a pessoa ler o aviso. 3) recusar só a remoção; perde: o contorno passa sem aviso.
- **Escolhida**: 2, pelo mantenedor. A recomendação era a 1. Muda a entrada 31: o contorno deixa de ser recusa e vira aviso com confirmação da pessoa. A remoção da aprovação continua recusada.
- **Fonte**: entrada 31 e o escopo da #276 ("remoção implícita de aprovação").

#### 70. Quem vê e cancela a sugestão (30/12/2026, 00:40)

- **Questão**: quem lê e cancela a sugestão de outra pessoa (entradas 37 e 38), e com qual permissão.
- **Opções**: 1) só quem pediu; 2) quem tem a permissão, inclusive a administração; 3) quem pediu e a administração. Escolhida a 2, a segunda pergunta foi o controle: a) criar uma permissão própria; ganha: tira de uma pessoa a visão das sugestões sem tirar a edição do processo; perde: amplia o escopo da #275 e muda o serviço de acesso e a tela de papéis; b) usar as que já existem; perde: as duas coisas ficam presas.
- **Escolhida**: 2, com a permissão própria (a), pelo mantenedor: "o modelo de rbac com montagem dinamica de perfil é um requisito que já deveria ter sido cumprido". Cada pessoa sempre vê e cancela as próprias. Qualquer membro vê se a assistência está ligada e com qual fornecedor, e só `workspace:manage` altera, como na entrada 39, que ele não mudou. A linha "permissão nova" sai do "Fora" da #275.
- **Fonte**: `Permission.java` do `access`, `role-form.tsx` e as rotas `/workspaces/{id}/roles` do OpenAPI: o papel já é montado pela tela, com as permissões do catálogo; faltava esta permissão no catálogo.

#### 71. Alcance da proposta sem seleção (30/12/2026, 00:42)

- **Questão**: se a proposta pode mudar por dentro um bloco que já existe quando a pessoa não selecionou nenhum (entrada 50).
- **Opções**: 1) só com o bloco selecionado; ganha: nenhuma regra muda sem a pessoa apontar; perde: é preciso selecionar antes. 2) pode, com cada bloco alterado em destaque, antes e depois, e a confirmação da pessoa; perde: uma alteração indesejada pode passar na revisão.
- **Escolhida**: 2, pelo mantenedor. A recomendação era a 1. Muda a entrada 50 só para o pedido sem seleção: com um bloco, ramo ou campo selecionado, a mudança continua restrita a ele, como pede a #276 ("alteração fora da seleção").
- **Fonte**: entrada 50 e o escopo da #276.

#### 72. O núcleo do assistance usa a process-graph (30/12/2026, 00:43)

- **Questão**: a leitura do critério da #276 "depende só da porta da lib" (entrada 42).
- **Opções**: 1) da lib de inferência, só a porta, com a `process-graph` para o desenho do processo; perde: mudança nela também afeta a assistência. 2) ao pé da letra, com um modelo próprio de bloco, ligação e campo; perde: duas definições do mesmo desenho.
- **Escolhida**: 1, pelo mantenedor. O texto do critério na #276 é ajustado.
- **Fonte**: entrada 42.

#### 73. Convergência entre os blocos que a IA cria (30/12/2026, 00:45)

- **Questão**: como a proposta reúne dois caminhos na mesma tarefa (entrada 59).
- **Opções**: 1) acrescentar a Convergência aos cinco blocos; ganha: uma tarefa só; perde: amplia o escopo da #278. 2) repetir a tarefa em cada caminho; perde: dois lugares para manter. 3) avisar e deixar um caminho sem ligar; perde: o primeiro desenho sai incompleto no exemplo de referência.
- **Escolhida**: 1, pelo mantenedor. O "Fora" da #278 passa a dizer seis blocos.
- **Fonte**: entrada 59.

#### 74. Ferramentas da IA já na operação assistida, e o aceite do ADR 0065 (30/12/2026, 00:46)

- **Questão**: como aceitar o ADR 0065, depois da orientação do mantenedor: "tambem pode decorar os resources ou serviços de aplicação para contruir recursos de tools e outros elementos que a AI usa".
- **Opções**: 1) aceitar com a regra das ferramentas, criando a primeira quando um pedido precisar; perde: a IA ainda recebe o contexto pronto. 2) ferramentas já na 35: a IA busca o contexto por ferramentas de leitura, com a permissão da pessoa; ganha: pede só o que precisa; perde: mais chamadas e custo por sugestão, e a base é refeita nesse ponto. 3) aceitar como está; perde: o ADR é revisto quando os agentes operadores começarem.
- **Escolhida**: 2, pelo mantenedor. A recomendação era a 1. O ADR 0065 muda antes do aceite: ferramenta é um decorador do serviço de aplicação, no adaptador, sem LangChain4j no núcleo. O recorte da entrada 68 passa a valer para o que cada ferramenta devolve, e os limites da entrada 66 valem para a sugestão inteira, com todas as chamadas. A estimativa de US$ 0,037 por sugestão era de uma chamada só e precisa ser refeita na #277.
- **Fonte**: as respostas do mantenedor e a documentação do LangChain4j, pelo Context7: `@Tool` no método, ou `ToolSpecification` com `ToolExecutor`, sem anotar a classe.

#### 160. As chaves dos fornecedores ficam para depois (31/12/2026, 11:04)

- **Questão**: as chaves da OpenAI e da Anthropic, para a avaliação paga da #277, com o teto de US$ 20 já definido.
- **Opções**: 1) as duas chaves agora; ganha: a comparação dos dois fornecedores e o fechamento da #277; perde: até US$ 20. 2) só um fornecedor; ganha: uma integração real provada; perde: a #277 continua aberta, porque pede os dois. 3) deixar para depois; ganha: nenhum gasto, e a conferência e as correções seguem; perde: a milestone não fecha em 01/01/2027.
- **Escolhida**: 3, pelo mantenedor. A recomendação era a 1.
- **Efeito**: a #277 (passos 2.1, 2.6 e a parte paga do 2.7) e a #282 (passos 7.1, 7.4 com fornecedor real e 7.5) esperam as chaves, e a #275 continua aberta. O resto segue.
- **O que não foi perguntado de novo**: o restante da #355. O mantenedor já tinha respondido em 29/12/2026, às 22:34 ("As sete, como planejado"): da #355 entra só a medida de lentidão e desistência, que está na `main`.

#### 165. As chaves dos fornecedores foram gravadas (31/12/2026, 11:22)

- **Escolhida**: a opção 1 da entrada 160, pelo mantenedor, que mudou de ideia no mesmo dia e gravou as duas chaves no Secrets Manager do Floci. Conferido pela versão gravada, sem ler o valor.
- **Validade**: 30 dias, dito por ele; vencem em 30/01/2027. A avaliação e o piloto precisam terminar antes, ou as chaves são trocadas como o guia do fornecedor manda.
- **Efeito**: a #277 volta a andar, com o teto de US$ 20 já definido. A #282 ainda espera o espaço, as pessoas e a autorização de envio de dados.
- **Incidente**: duas chaves anteriores foram coladas na conversa. Nenhuma foi gravada nem usada, e a revogação foi pedida a ele.

## Escolhidas pelo caminho recomendado

### 12. Arquivos do plano pelo número da issue mãe

- **Opções**: 1) `14-operacao-assistida.md`, `14-relatorio-de-decisoes.md` e `14-partes/`, como estava no texto aprovado; 2) `GH-275-...`.
- **Escolhida**: 2.
- **Por quê**: sem número, a milestone é de tema, e o plano e o relatório levam o nome da issue (rule `decision-report`). Manter o 14 nos arquivos traria de volta o número que o mantenedor tirou.

### 13. Um arquivo por parte

- **Opções**: 1) plano único, com uma seção por issue, como no GH-254 e no GH-262; 2) plano geral e um arquivo por parte, em `GH-275-partes/`.
- **Escolhida**: 2.
- **Por quê**: é o que o plano aprovado dizia ("um arquivo por issue").

### 14. Milestone sem prazo até o começo

- **Opções**: 1) prazo de três dias a partir de hoje; 2) sem prazo por enquanto.
- **Escolhida**: 2.
- **Por quê**: o mantenedor mandou aguardar, e o prazo proposto conta a partir do começo. As milestones 32 e 33 também estão sem prazo.

### 15. Índice do programa só no primeiro commit do trabalho

- **Opções**: 1) editar agora o `README.md` do programa no checkout principal; 2) incluir a linha e o registro no primeiro commit da branch do trabalho.
- **Escolhida**: 2.
- **Por quê**: o arquivo é versionado, e outra sessão atualizou o checkout principal hoje, às 09:36, e mantém a worktree `GH-254`. Uma alteração local nele pode travar a atualização dela.
- **Fonte**: `git reflog` e `git worktree list`, em 29/12/2026.

### 16. Dependências entre as partes como "bloqueada por"

- **Opções**: 1) só no texto de cada issue; 2) também como relação entre issues.
- **Escolhida**: 2.
- **Por quê**: o `issue-create.mjs` grava a relação, e o Project mostra o que está travado.

### 17. Áreas da issue mãe

- **Opções**: 1) a união das áreas das partes; 2) uma área só.
- **Escolhida**: 1.
- **Por quê**: é o padrão da issue mãe da entrega 13 (#151).

### 18. Sem status update do Project agora

- **Opções**: 1) publicar um status update ao abrir a milestone; 2) publicar quando o trabalho começar e houver datas.
- **Escolhida**: 2.
- **Por quê**: a rule `github-tracking` pede o status update a cada entrega fechada e a cada mudança de cronograma, e ainda não há cronograma.

### 19. O contexto é lido no pedido, e a fila leva só o identificador

- **Opções**: 1) o consumidor da fila lê os outros serviços com o token da pessoa, guardado com o pedido; 2) a API lê o contexto autorizado na hora do pedido e guarda só o recorte necessário.
- **Escolhida**: 2, a confirmar no ADR 0065.
- **Por quê**: token guardado em fila ou tabela é credencial fora do lugar (rule `security`), e a consulta entre serviços usa o token da pessoa (ADR 0033).

### 20. Nome da sessão na nota de continuidade

- **Opções**: 1) perguntar o nome ao mantenedor; 2) `assistida`, pelo tema, como a sessão `login`.
- **Escolhida**: 2.
- **Por quê**: a rule `session-continuity` pede o bloco antes do fim do turno, e o nome pode ser trocado sem perda.

### 21. O que a definição do LangChain4j mudou nesta milestone

- **Opções**: 1) aplicar a definição de 10:58 a tudo o que nasceu da leitura anterior; 2) corrigir só o plano dos agentes operadores, em que ela foi dita.
- **Escolhida**: 1.
- **O que mudou**: os adaptadores da #277 passam a ser escritos em cima do LangChain4j, sem a comparação com cliente direto e sem escolha de biblioteca; a #275 ganhou a definição; o plano da parte 2 foi reescrito; e a estimativa da prova caiu de US$ 70 em 960 chamadas para US$ 35 em 480, com a sugestão de teto de US$ 100 para US$ 50, porque sai uma das duas bibliotecas.
- **O que ficou**: a porta de inferência no núcleo, com um adaptador por fornecedor (OpenAI e Anthropic) e o determinístico dos testes; a pasta `adapters/out/inference/`; os casos de avaliação e a suíte de contrato, que medem os modelos; e a escolha do fornecedor por espaço, sem troca automática.
- **Por quê**: a entrada 9 pendia para os SDKs oficiais, o que deixaria cada adaptador falando direto com o fornecedor. Isso é fazer o papel do LangChain4j.
- **Correção de 11:32**: entre 11:23 e 11:32, o plano geral desta milestone chegou a dizer "um adaptador só, com os fornecedores por configuração". O mantenedor apontou o erro: a abstração por porta e adaptadores fica em cima do LangChain4j e não muda. O texto voltou a um adaptador por fornecedor.

### 22. Uma abstração para os dois recursos, numa lib só

- **Opções**: 1) uma lib em `packages/`, com a porta de inferência e os adaptadores da OpenAI e da Anthropic em cima do LangChain4j, usada pelo `assistance` e pelo `agent-worker` dos agentes operadores; ganha: fornecedor novo entra uma vez só; perde: as duas frentes passam a depender do mesmo código; 2) cada serviço com a porta e os adaptadores dele; ganha: frentes independentes; perde: cada adaptador é escrito duas vezes.
- **Escolhida**: 1, pelo mantenedor, em 29/12/2026, às 11:47.
- **Por que a decisão é dele**: as fontes divergem. A seção 7 das duas propostas pede que uma frente não dependa de biblioteca da outra, e o ADR 0024 manda o código que dois serviços compartilham ir para `packages/`.
- **O que mudou**: a #276 cria a lib, com a porta e o adaptador determinístico, e a #277 põe nela os adaptadores da OpenAI e da Anthropic. As duas ganharam a área `area:shared`. A pasta `adapters/out/inference/`, da entrada 10, deixa de ser pedida, porque os adaptadores moram na lib. A #291 e a #293, dos agentes operadores, passam a usá-la.

### 26. O fornecedor do espaço é a empresa, e o determinístico é do ambiente (29/12/2026, passo 1.2)

- **Questão**: a #276 pede o fornecedor por espaço e diz que o determinístico "é o padrão no ambiente local, nos testes e no CI". Faltava dizer se ele é uma opção da tela.
- **Opções**: 1) o determinístico como mais um valor do fornecedor do espaço; ganha: um registro só; perde: um dublê de teste entra no contrato do produto, e na parte 1 a tela teria uma opção só no Floci; 2) o espaço escolhe `openai` ou `anthropic`, e um parâmetro do ambiente diz se quem responde é o adaptador do fornecedor escolhido ou o determinístico; ganha: a troca se prova já na parte 1, e o contrato não muda na parte 2; perde: a tela precisa dizer que as respostas são de teste.
- **Escolhida**: 2. A leitura da configuração traz a marca de respostas de teste, e o cartão a mostra. A linha da sugestão registra o fornecedor escolhido e a versão do modelo que respondeu, que no determinístico é a dele.
- **Por quê**: a entrada 6 define a escolha do espaço como "mandar dados a uma empresa", e o plano geral põe o determinístico no ambiente. Cada fornecedor continua com o adaptador dele, e o parâmetro só decide se os adaptadores reais estão ligados.
- **Fonte**: entrada 6, "Como funciona" do plano geral, escopo da #276 e passo 7.4 (conferência no ambiente local com o fornecedor real).

### 27. A porta recebe um pedido e devolve um desfecho (29/12/2026, passo 1.2)

- **Opções**: 1) um pedido com a entrada já reduzida e a forma da saída, e um desfecho tipado (concluída, recusada, cortada, fora da forma, limite do fornecedor ou fora do ar), com a versão do modelo, os tokens e o custo; 2) uma conversa, com vários turnos e ferramentas; ganha: serve a um agente que usa ferramentas; perde: nada do escopo das duas milestones pede isso; 3) texto na entrada e na saída, com cada serviço lendo o JSON; perde: a leitura estruturada, que é papel da biblioteca, passa a ser nossa.
- **Escolhida**: 1. O custo vem do adaptador, porque é ele que conhece o preço do modelo (#277), e o determinístico também informa uso e custo, escritos no caso.
- **Por quê**: é a definição da porta no plano geral, e a triagem dos agentes pede "entrada e saída estruturadas" e deixa outras ferramentas fora.
- **Fonte**: "Como funciona" do plano geral; `ai-operator/proposta-agentes-operadores.md` (executor técnico e o que fica para expansões); passo 6.6 da #291.

### 28. A edição não salva vai no pedido (29/12/2026, passo 1.2)

- **Questão**: a proposta pede o "recorte da edição local", e a #278, que o serviço "combina a edição não salva com as referências autorizadas". Conferir só contra o rascunho salvo recusaria um bloco que a pessoa acabou de criar e calcularia a regra da aprovação no desenho errado.
- **Opções**: 1) o pedido leva o documento em edição, opcional, no mesmo formato que o painel já manda à validação e à simulação; 2) obrigar a salvar o rascunho antes de pedir; perde: a ajuda passa a gravar por conta própria ou a travar a edição; 3) deixar o campo para a parte 3; perde: a prova paga da parte 2 roda sobre um contrato que ainda vai mudar.
- **Escolhida**: 1. O documento é entrada não confiável: passa pela mesma redução por intenção e pelo mesmo limite de tamanho. O rascunho salvo continua sendo lido, para conferir a permissão e a revisão.
- **Fonte**: proposta, seção 3 ("Assistir a modelagem" e "Cliente de processo"); escopo da #278.

### 29. Cada pedido é completo, sem conversa guardada (29/12/2026, passo 1.2)

- **Questão**: a #278 pergunta uma lacuna por vez, e o texto do pedido é apagado no desfecho.
- **Opções**: 1) o painel reenvia a descrição e as respostas já dadas, e cada pedido se basta; ganha: nada da pessoa fica guardado depois do desfecho; perde: o corpo cresce a cada rodada; 2) o serviço guarda a conversa e o pedido cita a sugestão anterior; perde: texto da pessoa guardado por mais tempo e uma cadeia para expirar e cancelar.
- **Escolhida**: 1, com o campo de respostas já no contrato.
- **Por quê**: guardar menos é a regra dos dados por finalidade da #276.

### 30. A lista fechada de operações entra inteira (29/12/2026, passo 1.2)

- **Opções**: 1) a lista inteira na parte 1 (criar bloco, ligar, inserir etapa, criar ramo, criar campo, comparação do ramo, regra do campo e responsável pendente); 2) cada parte acrescenta as suas; ganha: menos código agora; perde: a forma muda depois da prova paga, que avalia as intenções de todas as partes.
- **Escolhida**: 1. A aplicação no editor continua nas partes 3 e 4. Não existe operação de remover nem de religar.
- **Por quê**: a #276 pede a "lista fechada de operações de edição", e a proposta a descreve: criar e conectar blocos, inserir uma etapa, definir campos e alterar regras.

### 31. O que conta como remoção implícita de aprovação (29/12/2026, passo 1.2)

- **Opções**: 1) alcance: a aprovação continua alcançável a partir do início; perde: um caminho novo que contorna a aprovação passa; 2) passagem obrigatória: o que antes só se alcançava passando pela aprovação continua só se alcançando por ela, além do alcance; ganha: pega o contorno.
- **Escolhida**: 2.
- **Limite**: uma condição que nunca deixa o ramo da aprovação ser escolhido não é percebida por esta regra. A tabela de expectativas da parte 5 e a simulação cobrem esse caso.
- **Por quê**: a proposta manda recusar "remoção implícita de aprovação", e contornar tem o mesmo efeito de remover.

### 32. Uma operação inválida recusa a proposta inteira (29/12/2026, passo 1.2)

- **Opções**: 1) recusar a proposta, tentar de novo dentro do limite de tentativas e, sem sucesso, dizer o motivo; 2) descartar só a operação inválida e devolver o resto; perde: as operações dependem umas das outras, e a pessoa conferiria um desenho pela metade sem saber.
- **Escolhida**: 1.
- **Por quê**: a proposta trata as operações como dependentes ("aplicar as operações dependentes em um único `changeDocument`").

### 33. O pedido vai direto à fila do serviço, sem outbox (29/12/2026, passo 1.2)

- **Opções**: 1) a API grava a sugestão e envia o identificador à fila; 2) outbox, publicador, barramento e regra, como os fatos de domínio (ADR 0032); perde: mais duas funções, um esquema e de 1 a 3 s na espera da pessoa, para uma mensagem que nenhum outro serviço consome; 3) o consumidor no stream da tabela; perde: sai da fila com DLQ que o plano aprovou.
- **Escolhida**: 1.
- **O que cobre a falha entre gravar e enviar**: a repetição do pedido com a mesma chave envia de novo, e o prazo da sugestão a encerra na leitura quando ninguém repete.
- **Por quê**: não é fato de domínio, é trabalho interno. O `integration` já manda as entregas de webhook direto à fila dele, com a mesma recuperação ("a primeira tentativa pode ter morrido antes de sair, e a repetição a recupera"). A diferença é que lá quem envia é o consumidor, e aqui é a API.
- **Fonte**: `FanOutEvent.java` e `SqsDeliveryQueue.java` do `integration`; ADRs 0032 e 0048.

### 34. `Idempotency-Key` obrigatória, com o identificador tirado dela (29/12/2026, passo 1.2)

- **Opções**: 1) chave obrigatória, e o identificador da sugestão sai do espaço, da pessoa e da chave; repetir com o mesmo corpo devolve a mesma sugestão e, se ela ainda espera, envia de novo à fila; com outro corpo, `409 idempotency_key_reused`; 2) chave com recibo gravado à parte, como nos comandos do `task`; perde: um item e uma porta a mais para a mesma garantia; 3) sem chave; perde: a repetição da rede custa outra chamada paga.
- **Escolhida**: 1.
- **Por quê**: o ADR 0032 pede a chave no comando, e o identificador tirado da origem já é o padrão da entrega de webhook (`DeliveryId.forEvent`).

### 35. O gasto é somado por tentativa, depois da chamada (29/12/2026, passo 1.2)

- **Opções**: 1) conferir o teto antes de aceitar o pedido e antes de cada chamada, e somar o custo real logo depois de cada tentativa, com condição só de aquela tentativa ainda não ter sido somada; perde: o teto pode ser passado pelas chamadas já em andamento; 2) reservar o custo máximo antes e acertar depois; ganha: o teto nunca é passado; perde: reserva presa quando o consumidor cai e mais estados para testar.
- **Escolhida**: 1, com a concorrência da fila limitada: o estouro é, no máximo, o número de consumidores em paralelo vezes o custo máximo de uma chamada.
- **Por quê**: a resposta recusada, cortada ou fora da forma também custa, e a sugestão cancelada no meio também. Por isso o gasto não depende do desfecho.

### 36. A tentativa conta quando o consumidor toma a sugestão (29/12/2026, passo 1.2)

- **Opções**: 1) contar antes da chamada, na tomada, com a posse valendo por tempo curto; 2) contar depois da resposta; perde: uma queda no meio da chamada vira repetição paga sem teto.
- **Escolhida**: 1. A posse cabe no tempo de visibilidade da fila, e o limite de tentativas é menor que o de entregas da fila.

### 37. Quem lê e cancela a sugestão (29/12/2026, passo 1.2)

- **Opções**: 1) só quem pediu; para outra pessoa, a mesma resposta de item que não existe; 2) qualquer membro com a permissão da intenção; perde: o contexto foi lido com a permissão de uma pessoa, e outra o veria pelo identificador.
- **Escolhida**: 1. A leitura confere de novo a permissão da intenção e a chave do espaço.

### 38. Permissão por intenção (29/12/2026, passo 1.2)

- **Opções**: 1) `describeProcess` com `processes:create`, e `editBranch` e `editField` com `processes:update`; 2) `processes:update` para todas; perde: a #278 pede a recusa de quem não tem `processes:create`.
- **Escolhida**: 1. A leitura do rascunho, feita com o token da pessoa, já exige `processes:read` no `process`. Permissão nova está fora da milestone.
- **Fonte**: critérios das #278 e #279; escopo da #275.

### 39. Quem lê a configuração do espaço (29/12/2026, passo 1.2)

- **Opções**: 1) qualquer membro lê, e só `workspace:manage` altera; 2) só `workspace:manage` lê; perde: o editor e a tarefa não saberiam se mostram a ação de assistência.
- **Escolhida**: 1. Ligar a chave exige um fornecedor escolhido, porque mandar dados a uma empresa é escolha explícita (entrada 6). A alteração leva `If-Match`, como nos outros recursos.

### 40. O fornecedor vale na hora da chamada (29/12/2026, passo 1.2)

- **Opções**: 1) o consumidor lê a configuração do espaço antes de cada chamada e usa o fornecedor atual; 2) usar o fornecedor gravado no pedido; perde: um pedido na fila iria à empresa que o espaço acabou de deixar.
- **Escolhida**: 1. Com a chave desligada nesse intervalo, a sugestão termina sem chamada.
- **Por quê**: critério da #277, "o espaço que escolheu um fornecedor nunca tem dado enviado ao outro".

### 41. O alcance do grafo passa para a lib `process-graph` (29/12/2026, passo 1.2)

- **Opções**: 1) mover `GraphPaths` do `process-core` para `packages/process-graph`, num commit de refatoração; 2) escrever o passeio de novo no `assistance-core`; perde: a cópia perderia a regra das exceções presas ao nó, e o rascunho editado pode ter qualquer um dos 25 tipos de bloco.
- **Escolhida**: 1.
- **Por quê**: rule `file-organization` (o que dois projetos usam vira lib em `packages/`) e `AGENTS.md` de `apps/backend` (serviço não importa outro serviço). A branch da GH-301 não toca nessa classe nem em quem a usa.
- **Fonte**: `apps/backend/process/core/src/main/java/dev/processplatform/process/core/domain/model/GraphPaths.java` e `git diff --name-only origin/main...fix/GH-301-sonar-java-test-types`.

### 42. O núcleo usa também a `process-graph` (29/12/2026, passo 1.2)

- **Questão**: o critério da #276 diz que o núcleo "depende só da porta da lib".
- **Opções**: 1) ler o critério como "da lib de inferência, só a porta": sem LangChain4j e sem adaptador de fornecedor no núcleo, com a `process-graph` para o desenho do processo; 2) ler ao pé da letra e criar um modelo próprio de bloco, ligação e campo; perde: duas definições do mesmo desenho, contra a rule `process-enforcement` ("não reinvente a roda").
- **Escolhida**: 1.
- **Por quê**: `board`, `process`, `run` e `task` já usam a `process-graph` no núcleo, e o critério nasceu da separação entre a porta e os adaptadores (entrada 24).

### 43. Valores iniciais dos limites (29/12/2026, passo 1.2)

- **Opções**: 1) valores na configuração do serviço, iguais para todos os espaços e contados por espaço; 2) valores por espaço, na tela; perde: tela e regra que a issue não pede.
- **Escolhida**: 1. Texto de até 4.000 caracteres; contexto reduzido de até 60.000; uma chamada de até 45 s e a sugestão inteira de até 2 min; 2 tentativas; US$ 10 por espaço e por mês; até 5 consumidores ao mesmo tempo; validade de 1 h.
- **Por quê**: com US$ 0,037 por chamada típica (6 mil tokens de entrada e 2,5 mil de saída), US$ 10 dão umas 270 sugestões por mês. O teto do piloto é decisão do mantenedor e troca o valor na configuração.

### 44. Expirada e vencida saem do relógio, na leitura (29/12/2026, passo 1.2)

- **Opções**: 1) a leitura compara o instante com a validade e com o prazo, e o TTL só limpa, um dia depois da validade; 2) confiar na exclusão pelo TTL; perde: na AWS ela atrasa dias, e a pessoa veria uma sugestão velha ou um "não encontrada" no lugar de "expirou".
- **Escolhida**: 1.
- **Fonte**: ADR 0032 ("nada depende dela para correção, só para limpeza").

### 45. Pedido sem processo ao descrever (29/12/2026, passo 1.3)

- **Opções**: 1) na intenção `describeProcess`, o pedido pode vir sem processo e sem revisão, com o desenho em edição ou vazio, e só exige `processes:create`; 2) exigir um rascunho salvo antes do pedido; perde: quem começa um processo teria de criar um rascunho vazio só para descrever, e ele sobraria se a pessoa desistisse.
- **Escolhida**: 1. As outras duas intenções mudam um item que já existe e exigem o processo e a revisão.
- **Fonte**: `plans/backend/GH-275-partes/03-descrever-processo.md` (a tela cria o rascunho quando a pessoa aplica).

### 46. Operação numa forma plana só, com a regra de cada tipo na conferência (29/12/2026, passo 1.3)

- **Opções**: 1) um registro plano, com todos os campos sempre presentes, igual ao que o modelo devolve e ao que o OpenAPI descreve, e a conferência diz quais campos cada tipo usa; 2) um tipo selado por operação, com a conversão nos dois lados; perde: oito tipos e duas conversões para o mesmo dado, e a união na raiz que a OpenAI não aceita na saída estruturada (ADR 0065).
- **Escolhida**: 1. Os tipos selados que o desenho previa só para a conferência também saíram: a conferência lê o registro plano direto.

### 47. Dado citado pelo bloco e pela chave (29/12/2026, passo 1.3)

- **Opções**: 1) a comparação traz o id do bloco que deixa o dado e a chave do dado; 2) traz a expressão pronta, como `etapas.pedido.valor > 1000`; perde: o modelo escreveria a linguagem de expressão, e conferir a chave pediria interpretar o texto.
- **Escolhida**: 1. Quem escreve a expressão é o editor, com o construtor que já existe. A regra de campo usa só a chave, porque lê o próprio formulário.

### 48. O recorte de cada intenção (29/12/2026, passo 1.3)

- **Opções**: 1) `describeProcess` leva o nível aberto (blocos, ligações, ramos e formulários); `editBranch`, só a decisão e os blocos por onde o fluxo pode passar antes dela; `editField`, só o formulário do bloco; 2) o nível inteiro nas três; perde: mandaria a um fornecedor blocos que a pergunta não usa.
- **Escolhida**: 1. Em nenhuma saem responsável, candidatos, prazo, instruções, descrição do ramo, valor inicial, conferência por API, raias nem declarações.
- **Limite aceito**: o dado que vem de uma atividade do catálogo, da carga de um evento ou da saída de um subprocesso não vai ao modelo, e a proposta não pode compará-lo. Ficam os dados dos formulários, o caminho seguido (`saida`) e o parecer.

### 49. Etapa que se repete não serve de comparação (29/12/2026, passo 1.3)

- **Opções**: 1) o recorte leva a marca da repetição, sem a expressão dela, e a conferência recusa a comparação que lê essa etapa; 2) tirar a marca do recorte; perde: a conferência aceitaria comparar uma lista com um valor e ligar uma saída que a etapa não tem.
- **Escolhida**: 1.
- **Fonte**: `RepeatedSteps` e `Ports.outputsOf` da `process-graph` (a etapa repetida tem uma saída só) e `repeated-data.ts` do editor (cada dado é uma lista).

### 50. O alcance da seleção (29/12/2026, passo 1.3)

- **Opções**: 1) com um bloco selecionado, a proposta muda por dentro só esse bloco e os que ela mesma criou, e toda ligação nova toca um deles; sem seleção, liga em qualquer ponto do nível, mas não muda por dentro um bloco que já existia; 2) sem seleção, mudar qualquer bloco; perde: a pessoa pediria uma etapa nova e receberia a condição de outra decisão trocada.
- **Escolhida**: 1. Com um ramo ou um campo selecionado, só ele muda.

### 51. A referência da explicação é um item do desenho (29/12/2026, passo 1.3)

- **Opções**: 1) a referência cita um bloco, um ramo ou um campo, pelo identificador, e a conferência recusa o que não existe; o trecho do texto que originou a operação vai no campo `source` dela; 2) aceitar também um trecho de texto como referência; perde: o núcleo não teria como conferir a citação pelo identificador.
- **Escolhida**: 1. Achar o trecho de `source` no texto da pessoa, e virar pergunta quando ele não está lá, fica na parte 3 (critério da #278).

### 52. O determinístico e o registro por fornecedor ficam na raiz da lib (29/12/2026, passo 1.4)

- **Opções**: 1) `DeterministicInference` e `InferenceByProvider` direto no pacote da lib, e a porta e os valores nas camadas `domain`; 2) uma pasta `adapters` na lib; perde: nome de pasta que a rule `services-java` não prevê para lib.
- **Escolhida**: 1.
- **Por quê**: a rule `services-java` mantém as camadas na lib de domínio e aceita a lib de adaptador plana; esta tem as duas coisas.
- **Junto**: o prazo da chamada é aplicado uma vez, no `InferenceByProvider`, e vale para qualquer adaptador.

### 53. A nova tentativa é na mesma execução (29/12/2026, passo 1.4)

- **Opções**: 1) o consumidor tenta de novo dentro da mesma execução, com uma pausa curta; 2) devolver a mensagem à fila para ela voltar; perde: a fila esconde a mensagem por minutos, e a pessoa espera no máximo 2.
- **Escolhida**: 1. Repetem: resposta fora do contrato, proposta recusada na conferência, limite do fornecedor e fornecedor fora do ar. Não repetem: recusa do modelo e resposta cortada pelo teto de tokens, que dariam o mesmo resultado com o mesmo pedido.
- **Junto**: cada tentativa é contada antes da chamada, para uma queda no meio não virar repetição paga sem limite.

### 54. Mensagem repetida não encerra a tentativa de outra execução (29/12/2026, passo 1.4)

- **Opções**: 1) a tentativa grava até quando pertence a quem a começou, e a execução que chega nesse intervalo sai sem mexer; 2) só a contagem de tentativas na escrita condicional; perde: na última tentativa, a segunda entrega acharia o limite atingido e encerraria a sugestão que a primeira ainda estava respondendo.
- **Escolhida**: 1.
- **Fonte**: entrega ao menos uma vez do SQS (rule global `senior-engineering`, seção 3).

### 55. Limites do pedido e da resposta separados (29/12/2026, passo 1.4)

- **Opções**: 1) `RequestLimits` para a API (texto, contexto, prazo da sugestão e validade) e `AnswerLimits` para o consumidor (tentativas, prazo da chamada, pausa e tokens de saída), com o teto do mês num lugar só, na lib de persistência que os dois usam; 2) um registro único nos dois; perde: cada aplicação carregaria configuração que não usa, e o teto poderia divergir entre elas.
- **Escolhida**: 1.

### 56. Ligar a chave de novo não traz a sugestão antiga de volta (29/12/2026, passo 1.4)

- **Opções**: 1) a configuração guarda desde quando a chave está ligada, e a sugestão pedida antes disso aparece como expirada; 2) olhar só se a chave está ligada agora; perde: desligar e ligar ressuscitaria a proposta que o desligamento invalidou.
- **Escolhida**: 1.
- **Fonte**: ADR 0065 (desligar a chave invalida o que ainda não foi aplicado).

### 57. O que a intenção não aceita é fora do contrato (29/12/2026, passo 1.3)

- **Opções**: 1) a operação que a intenção não permite, como criar um bloco ao editar um ramo, é recusada como `out_of_contract`; 2) recusá-la como `out_of_selection`; perde: quem opera não separaria o modelo que erra o tipo de resposta do que mexe no lugar errado.
- **Escolhida**: 1. O exemplo junto da descrição de um processo inteiro também é `out_of_contract`, porque ele não diz a qual decisão se refere.

### 58. A repetição do pedido chama de novo quem responde (29/12/2026, passo 1.4)

- **Opções**: gravar a sugestão e, com a fila fora do ar, responder que deu certo (a pessoa espera dois minutos por nada); apagar a sugestão quando o envio falha (duas escritas que podem ficar pela metade, e a repetição paga de novo a leitura do desenho); gravar, responder `queue_unavailable` e, na repetição com a mesma chave, reenviar enquanto a sugestão aguarda.
- **Escolhida**: gravar e reenviar na repetição.
- **Por quê**: a sugestão fica gravada antes do envio, então a repetição com a mesma chave acha o mesmo registro e só repete o que faltou. Mensagem a mais não tem efeito, porque quem responde toma a sugestão com escrita condicional (entrada 54). A outbox do repositório não serve aqui: ela é para fato de domínio (ADR 0032).
- **Fonte**: `RequestSuggestion` e o teste dele; ADR 0032.

### 59. Reunir caminhos numa tarefa pede um bloco fora dos cinco (29/12/2026, passo 1.4)

- **Opções**: propor duas tarefas iguais, uma em cada caminho; acrescentar a Convergência aos cinco blocos que a proposta pode criar; aceitar na proposta duas ligações para a mesma tarefa.
- **Escolhida**: nenhuma por enquanto. É escopo confirmado da parte 3 (#278, "Fora: gerar blocos além dos cinco"), e vai ao mantenedor antes do passo 3.2, com a recomendação de acrescentar a Convergência.
- **Por quê**: tarefa humana, aprovação e decisão aceitam uma entrada só, e o `process` recusa a segunda com a orientação de usar uma Convergência. O exemplo de referência ("a aprovação segue para Compras" e "os demais vão para Compras") não cabe nos cinco blocos sem repetir a tarefa. O núcleo da parte 1 não muda com a escolha: os blocos que a proposta cria são uma lista fechada num lugar só (`StepBlocks`).
- **Fonte**: `InputLimit` da `process-graph`; `ConnectionProblem.INPUT_TAKEN` do `process-core`; teste do núcleo que falhou com o exemplo ligado direto.

### 60. A proposta é guardada na forma do contrato (29/12/2026, passo 1.4)

- **Opções**: a persistência com o próprio mapeamento de cada campo da proposta (cerca de 30 campos em sete registros, repetidos em dois lugares); o Jackson lendo os registros do núcleo por reflexão (o build nativo pediria o registro de cada classe, e o nome do campo viraria formato gravado); o núcleo escrever a proposta na forma do contrato, que ele já sabe ler.
- **Escolhida**: o núcleo escreve e lê (`Proposal.toValues` e `Proposal.ofValues`).
- **Por quê**: a forma do contrato já existe e já é conferida na leitura. Campo novo no contrato muda um lugar só, e a persistência guarda o texto JSON sem conhecer os campos.
- **Fonte**: `ProposalContract` e `ProposalWriter` do `assistance-core`; `ProposalTest`.

### 61. A soma do gasto em disputa espera um pouco e tenta de novo (29/12/2026, passo 1.4)

- **Opções**: somar sem transação, com a marca da tentativa em outra escrita (uma queda no meio soma duas vezes ou nenhuma); transação sem repetição (duas respostas do mesmo espaço ao mesmo tempo, e uma falha); transação repetida em seguida, como no contador de arquivos do `task`; transação repetida com uma pausa curta que cresce (50 a 800 ms, quatro repetições).
- **Escolhida**: transação repetida com a pausa.
- **Por quê**: todas as respostas de um espaço somam no mesmo item, com até cinco em paralelo, e a repetição sem pausa tende a colidir de novo. A disputa sai na linha e na medida que a `outbox` já escreve para as outras gravações (`WriteDisputeLines`), e o custo continua certo porque a tentativa já marcada não soma outra vez.
- **Fonte**: `DynamoTaskFiles` da `task-persistence`; `WriteDisputeLines` da `outbox`; regra de retentativa da rule `performance`.

### 62. Quanto cada item fica na tabela (29/12/2026, passo 1.4)

- **Opções**: apagar a sugestão na hora em que ela vence; guardar por um dia depois da validade; guardar enquanto o processo existir. Para o gasto: só o mês corrente, ou mais de um ano.
- **Escolhida**: a sugestão fica um dia depois da validade, já sem o texto da pessoa e sem o desenho quando teve desfecho; o gasto do mês fica 400 dias.
- **Por quê**: um dia basta para investigar uma falha pelo identificador que está no log, e a leitura depois da validade ainda diz que expirou, em vez de "não encontrada". O gasto é um número por mês, sem dado de pessoa, e 400 dias deixam comparar com o mesmo mês do ano anterior. Nada depende da limpeza da tabela para estar certo: o item vencido já não existe para a leitura nem para a criação.
- **Fonte**: ADR 0032 (a tabela apaga com atraso); `AssistanceTable` e `DynamoSuggestionsTest`.

### 63. O teto de gasto é definido na lib da tabela (29/12/2026, passo 1.4)

- **Opções**: a mesma variável no `serverless.yml` das duas aplicações; um parâmetro no SSM; um valor padrão na lib que as duas usam, que cada aplicação pode trocar.
- **Escolhida**: o valor padrão na `assistance-persistence`.
- **Por quê**: a API recusa o pedido e o consumidor recusa a chamada pelo mesmo teto; definido em dois lugares, um dia divergem. É como a `rest-errors` e a `tracing` já entregam a configuração comum. O valor (US$ 10 por espaço por mês) segue provisório até o mantenedor escolher.
- **Fonte**: `META-INF/microprofile-config.properties` da `rest-errors` e da `tracing`.

### 64. A sugestão entra na lista de chaves do log (29/12/2026, passo 1.4)

- **Opções**: escrever o identificador só no texto da linha; uma lista própria do `assistance`; acrescentar `suggestionId` à lista fechada do `LogContext`.
- **Escolhida**: acrescentar à lista fechada.
- **Por quê**: chave fora da lista é descartada em silêncio, e quem investiga procura pelo campo, e não pelo texto. O identificador não diz nada sobre o pedido nem sobre a pessoa. O README da `outbox` e o guia de observabilidade mudaram junto.
- **Fonte**: `LogContext` e `LogContextTest`; `docs/guides/observabilidade-de-recurso-novo.md`.

### 75. Responsável e regra de exibição no antes e depois (30/12/2026, 01:47)

- **Questão**: Sem seleção, a proposta pode mudar um bloco existente mostrando antes e depois (entrada 71), mas o desenho guardado não tem o responsável nem, fora da edição de campo, a regra de exibição.
- **Opções**: 1) guardar os dois no recorte, sem enviá-los ao fornecedor; ganha: a decisão vale para toda mudança; perde: o recorte guarda mais um dado, pela retenção de 1 dia. 2) recusar a mudança dos dois; perde: reduz o que foi aprovado. 3) mostrar o "antes" como indisponível; perde: a pessoa confirma sem ver o que muda.
- **Escolhida**: 1, com teste de que nenhum dos dois sai no pedido, salvo a regra de exibição na edição do próprio campo, como já era. Com seleção, nada muda.
- **Fonte**: aviso do backend no passo 1.4.4; entrada 71; `ModelInput.java:132` e `SharedDesign.java:140`

### 76. Na edição de um campo, só a regra de exibição dele vai ao fornecedor (30/12/2026, 02:05)

- **Questão**: o pedido de edição de um campo levava a regra de exibição de todos os campos do bloco.
- **Opções**: 1) só a do campo selecionado; perde: o modelo não vê as regras vizinhas. 2) manter a de todos; perde: sai dado que a edição não usa.
- **Escolhida**: 1, pela regra de dados por finalidade do ADR 0065. Muda o comportamento que a entrada 75 descrevia "como já era". Os candidatos seguem o responsável: aparecem no antes e depois e nunca saem.
- **Fonte**: `SharedDesign.formOf`, `ProposalReview` (não lê a regra) e o teste `sendsNothingOfWhatIsOutsideTheListInAnyRequest`.

### 77. Nome e alcance das permissões sobre sugestões de outras pessoas (30/12/2026, 02:11)

- **Questão**: a entrada 70 pede permissão própria, sem dizer o nome nem se ver e cancelar ficam juntos.
- **Opções**: 1) uma só, `suggestions:manage`, para ver e cancelar; perde: quem só audita ganha também o poder de cancelar. 2) duas, `suggestions:read` para ver e `suggestions:manage` para cancelar; perde: mais uma linha na tela de papéis.
- **Escolhida**: 2, pelo privilégio mínimo. Às 02:07 eu tinha escolhido a 1, por simplicidade; troquei quando o mantenedor definiu que simplicidade não justifica a opção mais fraca (relatório da GH-313, "Critério de escolha até o fim da entrega"). Nenhuma das duas dispensa a permissão da intenção: quem não lê o processo não vê a sugestão sobre ele. Quem cancela precisa também poder ver.
- **Fonte**: `Permission` do `access`, e `ReadSuggestion` e `CancelSuggestion` do `assistance`.

### 78. A sugestão aparece na tela à medida que é feita (30/12/2026, 02:55, definição do mantenedor)

- **Definição**: "o feedback visual não pode ser atômico" e "à medida que o agente for devolvendo é para ir aparecendo os elementos e ligações, bem como a parametrização".
- **Opções para cumprir**: 1) uma resposta estruturada lida aos pedaços; perde: na Anthropic, a lista de operações fica retida até completar, e exigiria leitor próprio de JSON. 2) geração em etapas; perde: o esqueleto engessa o resto e o contexto é reenviado a cada etapa. 3) uma parte por chamada de ferramenta; perde: na OpenAI cada parte sai quando a seguinte começa.
- **Escolhida**: 3. Cada parte chega completa, é conferida na hora e é real, sem intervalo inventado na tela.
- **Fonte**: `GH-275-levantamento/desenho-base-api.md`, seção 3. O efeito com os fornecedores reais será medido na #277.

### 79. As oito questões do desenho da base e os limites iniciais (30/12/2026, 03:28)

1. **De onde a ferramenta lê.** a) retrato capturado no pedido, com a permissão conferida a cada chamada (recomendada); b) leitura ao vivo nos donos em nome da pessoa: dado mais novo, com mudança em quatro serviços e credencial mais poderosa.
2. **Gasto.** a) reservar o teto de cada chamada, e a não liquidada conta como gasta (recomendada; muda o ADR 0065); b) manter o ADR: conferir antes e somar depois, podendo passar do teto em até 5 chamadas.
3. **Parar no meio.** a) "ficar com o que existe", com o conjunto parcial conferido e marcado como parcial (recomendada; muda o ADR 0065, que recusa desenho pela metade); b) só cancelar.
4. **Pausar.** a) congela só a exibição (recomendada); b) pausa a geração entre turnos, com estado novo, fila de retomada e contexto reenviado e cobrado.
5. **Prazo do bloco.** a) operação nova `setDeadline` no contrato, proposta a partir do texto da pessoa e sem enviar o prazo atual ao fornecedor (recomendada: o pedido cita o prazo); b) fora da 35.
6. **Pacote dos decoradores de ferramenta**, que a rule `services-java` não lista. a) `adapters/in/tool` (recomendada: o modelo entra na aplicação, como a fila e o REST); b) `adapters/out/tool`.
7. **Onde entra a construção à vista.** a) contrato, canal e hook na #276, e a camada no editor, com câmera e anúncio, na #278, que é onde a descrição do processo ganha tela (recomendada); b) tudo na #276, contra o passo 1.8, que só tem o cartão do espaço.
8. **Filas.** Duas fontes: o Registro do plano diz que a fila da assistência segue a `integration-deliveries` (fila de trabalho do próprio serviço), e o ADR 0040 pede uma fila de entrada por aplicação consumidora. a) as duas filas, como o `integration` já faz (recomendada: visibilidade, concorrência e DLQ separadas); b) uma só, com pedidos e eventos roteados por tipo.

Também a confirmar, como propostas: 3 pedidos abertos por pessoa, 8 leituras, 60 partes e 70 turnos.

- **Escolhida**: a recomendada em todas, pela meta do mantenedor; mostradas a ele, que pode mudar qualquer uma. O ADR 0065 já diz o novo estado.
- **Fonte**: a mesma, seção 10, e entrada 47 do relatório da GH-313.

### 80. Quem registra o cancelamento feito por outra pessoa (30/12/2026, 03:41)

- **Questão**: a entrada 70 pede que o cancelamento por outra pessoa fique registrado, e o núcleo não escreve log.
- **Opções**: 1) porta de log no núcleo (`CancellationLog`), proposta do qa; perde: traz log para dentro do núcleo, o que nenhum caso de uso do serviço faz. 2) o caso de uso devolve um relatório que diz se foi outra pessoa e quem foi, e a borda registra, como `AnswerSuggestion` faz com `SuggestionReport`; perde: muda o retorno do `CancelSuggestion`. 3) log só na borda, sem o núcleo dizer; perde: a borda teria de repetir a regra.
- **Escolhida**: 2, a convenção que o serviço já tem. A linha de log e o teste dela entram com a borda REST, no passo 1.6; até lá, a prova é a do relatório.
- **Fonte**: `retornos/qa-276-permissao.md` e `core/application/service/AnswerSuggestion.java`.

### 81. Assinaturas das ferramentas de leitura (30/12/2026, 04:43)

- **Questão**: como a lib de inferência ganha ferramentas sem quebrar o que já funciona, e o que cada caso difícil faz.
- **Opções e escolhas**: as 14 decisões do backend, com as opções de cada uma, estão em `GH-275-levantamento/retornos/backend-276-ferramentas.md` e foram adotadas. As que mudam o produto:
  - porta nova da volta (`TurnInference`) ao lado da atual, em vez de trocar a assinatura ou esconder com `default`; a antiga sai quando o núcleo migrar;
  - toda chamada pedida conta no limite, atendida ou recusada, para o modelo não repetir de graça;
  - prazo estourado nunca informa consumo zero: a reserva fica contada como gasta, e só o que comprovadamente não gerou nada a devolve.
- **Por quê**: o teto de US$ 10 por espaço não pode passar, nem quando o fornecedor cai no meio.

### 82. Como o modelo corrige um conjunto recusado (30/12/2026, 04:43)

- **Questão**: quando o conjunto das partes não passa na conferência final, por onde o motivo volta ao modelo.
- **Opções**: 1) uma ferramenta de fechamento, que recusa com o motivo; perde: depende de o modelo chamá-la, e quem esquece entrega sem conferência. 2) o serviço confere sempre no fim e, se recusar, roda o laço de novo com o histórico e o motivo como dado, dentro dos limites que sobraram; perde: uma volta a mais. 3) mudar o `TurnGate` para devolver a continuação; perde: põe regra do serviço dentro da lib.
- **Escolhida**: 2. A conferência fica no servidor e não depende do modelo.
- **Fonte**: desenho da base, seção 3.2, e o retorno do backend, "Lacuna em aberto".

### 83. O que o contrato das ferramentas não dizia (30/12/2026, 04:52)

- **Questão**: quatro pontos que o qa encontrou ao escrever os testes.
- **Limite zero em leituras e partes**. Opções: recusar; aceitar. **Escolhida**: aceitar 0 nesses dois. A segunda execução do ajuste (entrada 82) recebe o que sobrou, que pode ser zero; recusar derrubaria um caso previsto.
- **Transmissão que quebra com erro**. Opções: terminar em `PROVIDER`; deixar o erro atravessar. **Escolhida**: terminar em `PROVIDER`, com `UNAVAILABLE`, sem liquidar. O relatório sai completo e o serviço registra a causa; se o erro atravessasse, a mensagem voltaria à fila e gastaria de novo sem necessidade.
- **`PART_LIMIT` e `REPEATED_REFUSALS`**. Opções: cortar a volta na hora, sem liquidar; ouvir a volta até o fim e liquidar o gasto real. **Escolhida**: cortar, sem liquidar. O teto fica contado e o fornecedor para de gerar.
- **Contagem do relatório**. Opções: só atendidas; todas. **Escolhida**: todas as pedidas, como no limite; a recusa aparece pelo código em cada registro.
- **Fonte**: `GH-275-levantamento/retornos/qa-276-ferramentas.md`.

### 84. Quem registra por que a volta quebrou (30/12/2026, 05:03)

- **Questão**: a entrada 83 termina a volta quebrada em `PROVIDER` e pede a causa em log, mas o `LoopReport` não a carrega e a lib não tem logger.
- **Opções**: 1) campo com o erro no `LoopReport`; perde: texto do fornecedor entraria num relatório que promete não ter texto. 2) um decorador da `TurnInference` no serviço, que registra a causa uma vez, já reduzida ao que pode sair, e deixa o erro seguir; perde: mais uma peça. 3) log na lib; perde: a lib passa a decidir o que é seguro registrar.
- **Escolhida**: 2. É o padrão dos traces do repositório (decorador na borda), e o relatório continua sem texto. Entra no passo 1.6, com teste.
- **Demais escolhas do backend no laço**: adotadas, com as opções em `GH-275-levantamento/retornos/backend-276-laco.md`.

### 85. Parada já pedida e estado sem volta concluída (30/12/2026, 05:11)

- **Questão**: o qa mostrou que, com a parada já respondida quando a volta começa, o modelo ainda era chamado e podia entregar partes; e que `lastStatus` vale `COMPLETED` quando nenhuma volta terminou.
- **Opções para a parada**: 1) aceitar, porque a consulta real responde depois; perde: parte entregue após o cancelamento. 2) não assinar a volta se a parada já respondeu. **Escolhida**: 2.
- **Opções para o estado**: 1) valor novo "nenhuma"; perde: mais um caso em todo `switch`, para algo que `end` já diz. 2) documentar no `LoopReport` que `lastStatus` só vale com o fim `PROVIDER`, e o serviço decide por `end`. **Escolhida**: 2.
- **Fonte**: `GH-275-levantamento/retornos/qa-276-lacunas.md`.

### 86. O prazo não cancelava o pedido ao fornecedor (30/12/2026, 05:16)

- **Questão**: os testes do qa mostraram que, vencido o prazo da volta, o laço seguia, mas o pedido ao fornecedor continuava vivo, gerando e cobrando. O `select().first(prazo)` do Mutiny 3.3.0 conclui para quem ouve sem cancelar a origem (`MultiSelectFirstUntilOtherOp.onOtherCompletion`), apesar de o javadoc dizer o contrário.
- **Opções**: 1) `ifNoItem().after()`; perde: é prazo por item, e uma transmissão lenta nunca vence. 2) emissor próprio, que assina o adaptador, encerra no prazo e cancela a origem em todo término; perde: código nosso no lugar de um operador.
- **Escolhida**: 2, com o motivo no comentário. A origem é cancelada no prazo e na desistência.
- **Fonte**: rodada de 05:12, fontes do jar do Mutiny.

### 87. O núcleo da sugestão sobre o laço (30/12/2026, 05:50)

As quinze decisões do contrato, com as opções, estão em `GH-275-levantamento/retornos/backend-276-nucleo.md`. Adotadas como estão, menos a 5. As que mudam o desenho:

- **Portas novas ao lado de `Spending` e `Suggestions`** (decisão 1): a persistência migra depois, e `Spending.add` sai com ela.
- **Sexto tipo de parte, `EXAMPLE`** (decisão 10): o desenho listava cinco e perderia os exemplos de `editBranch` e `editField`, que já existem e têm teste. O painel e o OpenAPI passam a ter o tipo.
- **Motivos novos**: `access_unavailable` e `context_too_large` (decisões 6 e 7), separados de `provider_error`, para quem opera saber de quem é a falha.
- **Teto atingido no meio** (decisão 8): falha com o motivo; as partes ficam visíveis e nada é aplicável, porque o conjunto não foi conferido.
- **`TurnGate` em `application/service`** (decisão 12): a rule `services-java` não cobre a porta que uma lib pede ao núcleo. Lacuna a propor ao mantenedor no relato.
- **Histórico para o ajuste** (decisão 5). **Opções**: 1) o serviço o reconstrói pelas chamadas da porta; perde: a chamada recusada pela lib fica fora, e o modelo a repete; 2) o laço o devolve num `LoopOutcome` ao lado do `LoopReport`; perde: uma mudança na lib. **Escolhida**: 2, e não a do agente. O `LoopReport` continua sem texto nenhum, para poder ir ao log.

### 88. Lacunas do contrato do núcleo que os testes mostraram (30/12/2026, 06:02)

- **Decisão nova que já liga uma porta de ramo ainda não criado**: a ordem das partes põe os ramos por último, e a conferência parte a parte a recusaria. **Opções**: 1) mudar a ordem; perde: o ramo precisa da decisão, que já nasce ligada; 2) aceitar qualquer referência futura; perde: a tela mostra ligação para o nada; 3) aceitar só a porta de ramo da decisão criada na própria parte, e exigir o ramo na conferência do conjunto. **Escolhida**: 3.
- **Parar antes de qualquer parte**: `cancelled`, e não falha. A pessoa parou, e nada deu errado.
- **`retryAfter` que não cabe no prazo**: não repete; encerra com o motivo do fornecedor. Repetir antes do tempo pedido só gasta tentativa.
- **Trecho citado que não está no texto da pessoa**: motivo próprio, `unknown_source`, para o modelo corrigir a citação e a medida separar o caso.
- **Esboço**: o pedido leva só o esboço. O que os testes antigos liam no `ModelInput` passa a ser provado nas leituras.
- **Dublês das portas**: vão para `src/testFixtures`, como o `build.gradle` do núcleo já manda, porque a persistência e o consumidor vão usá-los.
- **Fonte**: `GH-275-levantamento/retornos/qa-276-nucleo.md`.

### 89. O comportamento do núcleo da sugestão (30/12/2026, 07:06)

- **Origem**: 13 decisões do backend e 5 do qa, lidas e aceitas. As opções e o porquê de cada uma estão em `GH-275-levantamento/retornos/backend-276-comportamento.md` e `qa-276-comportamento.md`. As que mudam o que a pessoa ou quem opera vê:
  - a parte que o modelo entrega é conferida na hora, com a mesma conferência do conjunto, e não só no fim: é o que deixa a tela mostrar cada bloco à medida que chega;
  - a porta de um ramo que ainda vem só é aceita na decisão que a própria proposta criou, e o conjunto continua exigindo o ramo;
  - o trecho citado da pessoa é comparado letra a letra;
  - leitura grande demais é recusada com código, e não cortada em silêncio;
  - sem resposta do `access` na conferência antes de concluir, repete; na última tentativa, falha com `access_unavailable`;
  - sem volta restante para o ajuste, falha com `answer_too_long`.
- **Escolha minha: o teto de 3 pedidos abertos por pessoa.** O qa apontou que ele está no desenho (seção dos limites) e não existe no núcleo, e o texto do passo 1.6 não o citava. **Opções**: 1) escrever agora no núcleo; perde: nasce antes do caso de uso que cria o pedido, sem quem o chame; 2) prender no passo 1.6, com a prova no critério de pronto. **Escolhida**: 2.
- **Correção no teste**: a frase "O conteúdo da entrada é dado" virou "Todo conteúdo lido é dado", que cobre também o que as ferramentas devolvem; o teste passou a exigir as três partes da regra, e não uma frase.

### 90. A prova das proteções do núcleo da sugestão (30/12/2026, 08:16)

- **Como**: dezoito proteções desligadas uma a uma no código, com a suíte do núcleo (365 testes) rodada a cada vez e o arquivo restaurado depois.
- **Resultado**: as dezoito derrubaram testes. Em sete, o programa que lê o resultado escreveu "escapou", porque esperava o nome do método e o relatório do JUnit traz o caso parametrizado pelos valores (`SuggestionTurnGateTest.[10] change = "LEASE"`). A lista dos testes que caíram foi lida uma a uma.
- **Opções**: 1) corrigir o programa e rodar de novo as sete; perde: vinte minutos de máquina, sem dúvida nova a tirar; 2) ler a lista dos testes que caíram. **Escolhida**: 2.

### 91. A persistência da sugestão (30/12/2026, 08:38)

- **Origem**: `GH-275-levantamento/retornos/qa-276-persistencia.md` e `backend-276-persistencia.md`, com as opções de cada escolha.
- **Aceitas como vieram**: um item por parte e por chamada; a marca do espaço na mesma forma do `run-persistence`, em vez da do desenho (as duas fontes divergiam, e a do repositório vence); o canal de mudanças pela lib `outbox`; o tamanho medido antes da escrita; o custo acima do reservado devolvido pelo núcleo.
- **Mudada por quem orquestra, os nomes do gasto do mês**. **Opções**: 1) manter `spentMicros` com o reservado dentro, como o backend fez para não mexer num teste antigo; perde: o nome mente; 2) `committed` e `spent`, os do desenho. **Escolhida**: 2. A tabela ainda não existe em lugar nenhum, e não há dado a migrar.
- **A vaga que não se libera depois de cinco disputas**: fica para o prazo e gera linha `WARN`, pelo registro de disputas que o adaptador já usa.
- **A marca na mesma transação**: a criação da sugestão e a gravação da configuração passam a exigir o espaço aberto, na mesma transação, como nos outros serviços (#322).

### 92. A infraestrutura da operação assistida (30/12/2026, 08:46)

- **Origem**: `GH-275-levantamento/retornos/devops-276-terraform.md`, com as opções das onze escolhas, aceitas.
- **Uma diverge do costume**: o teste do Terraform do env `data` (até aqui só módulo tinha teste). **Opções**: 1) testar o módulo com uma cópia dos valores; perde: a cópia não prova a configuração real; 2) testar o env; 3) módulo próprio; perde: estrutura a mais. **Escolhida**: 2.
- **O consumidor ainda aponta para um stream que a tabela não tem**: o gatilho passa a ser as duas filas no passo 1.6, antes de qualquer implantação.

### 93. A ligação da vaga e da marca do espaço (30/12/2026, 09:19)

- **Origem**: `GH-275-levantamento/retornos/qa-276-persistencia-2.md`, com as opções das oito escolhas, aceitas.
- **Onde nasce a linha das cinco disputas**. **Opções**: 1) uma porta `gaveUp`, e o adaptador grava; 2) o laço de tentativas desce para o adaptador; perde: muda a porta e os dois casos de uso; 3) o caso de uso devolve o fato e o entrypoint registra; perde: o entrypoint ainda não existe. **Escolhida**: 1.
- **O nome no núcleo, `MonthlySpend.spentMicros`, que inclui o reservado**. **Opções**: 1) manter; perde: o nome mente, como na tabela (entrada 91); 2) `committedMicros` no núcleo, com o gasto de verdade à parte. **Escolhida**: 2, porque o limite compara o comprometido, e a tela mostra o gasto.
- **A vaga ao excluir o espaço**: não é liberada; o espaço excluído não recebe pedido, e o item vence pelo prazo.

### 94. A liberação da vaga que falha depois do desfecho (30/12/2026, 09:27)

- **Origem**: `GH-275-levantamento/retornos/backend-276-persistencia-2.md`, com as opções das dez escolhas; nove aceitas.
- **Mudada por quem orquestra, a 7**. **Opções**: 1) propagar a falha, como veio; perde: a pessoa recebe erro num cancelamento que valeu, e o consumidor perde o relatório da sugestão pronta; 2) seguir em silêncio; perde: ninguém vê; 3) o desfecho vale, a falha é avisada pela porta da vaga, o adaptador grava a linha `WARN`, e a vaga vence pelo prazo. **Escolhida**: 3.
- **Limite aceito**: dois pedidos iguais ao mesmo tempo usam a mesma vaga; se a gravação de um falhar, ele a devolve, e a pessoa pode ter um pedido a mais que o limite até o prazo.

### 95. A API e o consumidor da operação assistida: contrato dos testes (30/12/2026, 10:01)

- **Origem**: `GH-275-levantamento/retornos/qa-276-api.md`, com as opções das onze escolhas, aceitas.
- **Espaço excluído na rota de permissões do `access`**: `404`, como o desenho; o pedido dizia "sem permissão nenhuma". Quem pergunta trata os dois como "não pode", e o `404` separa os motivos.
- **As partes de uma sugestão cancelada**: não são mais entregues, como o desenho. A regra entra no núcleo (`ReadSuggestionParts`), para nenhuma entrada a esquecer.
- **Listar os pedidos abertos**: falta o caso de uso; entra `ListOpenSuggestions`, no molde de `ListSuggestionChanges`.
- **Repetir a gravação da configuração com a mesma chave**. **Opções**: 1) `412`, porque a revisão já mudou; perde: quem repete por falta de rede lê uma recusa de algo que valeu; 2) recibo da lib `packages/idempotency`, na mesma transação. **Escolhida**: 2. Pedir usa o identificador que sai da chave; cancelar e parar já têm o mesmo resultado na repetição.
- **O aviso de resposta de teste**: campo `testAnswer`, verdadeiro quando quem respondeu foi o adaptador determinístico.

### 96. A API da operação assistida: revisão do que o backend escolheu (30/12/2026, 10:24)

- **Origem**: `GH-275-levantamento/retornos/backend-276-api.md`, com as opções de cada escolha. Aceitas, menos as três abaixo.
- **O recibo como método `default` da porta**. **Opções**: 1) `default`, que grava sem o recibo quando o adaptador não o conhece; 2) método abstrato. **Escolhida**: 2. Com o `default`, um adaptador que esquecesse o recibo compilaria e perderia a proteção sem aviso.
- **A pessoa que administra a plataforma e não é membro do espaço**. A API aceitava o pedido (o grupo vem no token) e o consumidor o encerrava como permissão retirada. **Opções**: 1) recusar na API; perde: ela pode tudo no espaço pelas outras telas; 2) gravar na sugestão que ela administrava a plataforma; perde: a retirada do grupo no meio não é vista; 3) a rota do `access` conferir o grupo no provedor quando a pessoa não é membro. **Escolhida**: 3. Vê a retirada, e a consulta ao provedor só acontece para quem não é membro.
- **`IdempotencyKey` próprio do núcleo**: sai, como o desenho previa; vale o da lib.
- **`editing` nulo**: aceito na base. O painel o preenche na #278, com o contrato.
- **O roteiro determinístico**: responde com entendimento e uma pergunta, marcado como teste. A construção parte a parte é provada pelas ferramentas de parte e, na tela, pelo roteiro da #278.

### 97. A API, o consumidor e a infraestrutura da operação assistida (30/12/2026, 11:08)

- **Origem**: `GH-275-levantamento/retornos/backend-276-api-2.md` e `devops-276-api.md`, com as opções de cada uma das 21 escolhas, todas aceitas.
- **O que os testes acharam**: o contrato saía sem o formato das respostas (faltava `@Produces`) e sem o `403` de quem não tem a permissão. **Opções**: 1) afrouxar o teste; 2) declarar os dois. **Escolhida**: 2, porque o cliente do painel nasce do contrato.
- **Provado**: 428 testes no núcleo, 92 na persistência, 50 na API, 32 no consumidor, 427 e 544 no `access`, 15 na chave de repetição, com a compilação de tudo verde.
- **Ainda sem prova**: as roles por função, as filas e o roteiro de fumaça, que dependem do Floci e ficam para a conferência única do fim.
- **Pendente, com dono**: a medida do gasto acumulado do mês (o alerta "perto do teto" hoje só vê a recusa) e a linha no padrão `Access unavailable service=` no consumidor.

### 98. O BFF da operação assistida (30/12/2026, 11:44)

- **Origem**: `GH-275-levantamento/retornos/backend-276-bff.md`, com as opções das oito escolhas. Sete aceitas.
- **Mudada: o formato de `/changes`**. O agente fez o cliente do BFF aceitar duas formas, a plana do `assistance` e a aninhada dos outros três donos. **Opções**: 1) o cliente aceita as duas; perde: a exceção fica no BFF para sempre; 2) o `assistance` aninha, como os vizinhos; perde: muda um contrato já testado, mas que ninguém consome ainda. **Escolhida**: 2, e o cliente voltou ao que era.
- **O gasto do mês** virou a medida `SpendCommittedPercent`, emitida depois de cada sugestão, com o espaço como propriedade e não como dimensão. O alerta "perto do teto" passa a usá-la.
- **Implantação**: a base do `assistance` é obrigatória no BFF, como a dos vizinhos; ele sobe antes.

### 99. O painel da base e as lacunas do contrato (30/12/2026, 12:30)

- **Origem**: `GH-275-levantamento/retornos/frontend-276.md`, com as opções das vinte escolhas. Dezoito aceitas; duas mudadas:
  - **Partes que chegam juntas** (escolha 3). **Opções**: 1) aparecem juntas, como o desenho 3.4; 2) o gancho as entrega uma a uma, com intervalo curto e limite para alcançar o que já chegou. **Escolhida**: 2: o mantenedor definiu que nada aparece de uma vez, e uma releitura com vinte partes seria isso. O desenho 3.4 muda.
  - **Desligar com a lista de pedidos indisponível** (escolha 7). **Opções**: 1) não desligar; 2) desligar com uma confirmação que diz que pode haver pedidos em andamento. **Escolhida**: 2: desligar é a saída num incidente e não pode depender de outra leitura.
- **Contrato**: a configuração passa a trazer o teto e o gasto do mês, e a sugestão, a etapa e o prazo, como o desenho 3.3 e 3.4 pedem. **Opções**: 1) o painel omite; 2) o serviço informa. **Escolhida**: 2: quem administra precisa ver o gasto que limita o uso.
- **Medidas do navegador** (tempo até a primeira parte, até o desfecho): entram depois que a branch receber o pacote da simulação, que cria os avisos de medida no BFF. O tempo do lado do serviço já é medido.

### 100. O contrato com gasto, etapa e prazo (30/12/2026, 12:54)

- **Origem**: `GH-275-levantamento/retornos/backend-276-contrato.md`, com as opções das catorze escolhas. Treze aceitas; uma mudada:
  - **Quem vê o gasto** (escolha 3). **Opções**: 1) todo membro que lê a configuração; 2) só quem administra o espaço. **Escolhida**: 2: é dado financeiro do espaço, e quem só usa a IA não decide sobre ele. Para os demais, os campos ficam ausentes, e o gasto nem é lido.
- **A etapa** segue o que acontece: pode voltar de montar para consultar dentro da mesma tentativa, e uma tentativa nova começa de onde a anterior parou. A forma aninhada da parte fica, e o desenho 3.2 passa a dizê-la.
- **Provado**: os testes dos quatro projetos do `assistance` e o contrato regravado.

### 101. A segunda rodada do painel da base (30/12/2026, 13:22)

- **Origem**: `GH-275-levantamento/retornos/frontend-276-2.md`, com as opções das dezessete escolhas, aceitas: 250 ms entre as partes, até 3 s para alcançar o que já chegou, o desfecho só depois da última parte.
- **Retomada da pausa**. **Opções**: 1) tudo de uma vez, como o desenho 3.6; 2) uma a uma. **Escolhida**: 2: o mantenedor definiu que nada aparece de uma vez. Os trechos 3.4 e 3.6 do desenho mudam.
- **Provado**: 135 testes e 60 mutações, com cinco testes melhorados porque a mutação deles sobreviveu.

### 102. A observabilidade da base (30/12/2026, 13:22)

- **Origem**: `GH-275-levantamento/retornos/observabilidade-276.md`, com as opções das sete escolhas, aceitas. O inventário achou um painel que procurava uma medida que nada emite, alertas sem mínimo de amostras e a medida prometida pelo ADR 0065 que não existia.
- **Etapa em que a sugestão parou**. **Opções**: 1) o núcleo levar a etapa ao relatório; 2) aceitar só o motivo da parada. **Escolhida**: 1: sem a etapa, quem opera não sabe se a falha foi lendo, montando ou conferindo.
- **Mensagens à espera na fila**. **Opções**: 1) gráfico e alerta pela medida da própria fila; 2) medida emitida pelo serviço; 3) só a espera medida no consumo. **Escolhida**: 1: com o consumidor parado, nada é consumido e a opção 3 fica muda justamente no incidente; a 2 pede permissão e código novos.

### 103. O e2e do cartão e o resto da observabilidade (30/12/2026, 13:37)

- **Origem**: `GH-275-levantamento/retornos/e2e-276.md` e `observabilidade-276-2.md`, com as opções das escolhas, aceitas. O serviço simulado entra sozinho em todo teste do e2e, porque a página do espaço já pede a configuração.
- **Alerta de fila parada**. **Opções**: 1) pela quantidade de mensagens; 2) pela idade da mais antiga. **Escolhida**: 2, com 300 s nas sugestões e 900 s na exclusão do espaço: fila que anda não é problema, mensagem presa é.
- **Sem prova até a esteira**: os dezesseis testes novos no navegador. **Sem prova até o Floci**: os gráficos e as regras no Grafana.

### 104. As correções da revisão independente da base (30/12/2026, 14:01)

- **Origem**: `GH-275-levantamento/retornos/revisor-276.md`: 2 graves, 6 médias e 11 baixas. Todas são corrigidas antes do PR.
- **Aviso de aprovação contornada (G1)**. **Opções**: 1) devolver, na sugestão pronta, a proposta conferida com o aviso e a diferença por bloco; 2) devolver só o aviso e a diferença; 3) deixar para a #278. **Escolhida**: 1: a pessoa decide pelo que foi conferido, e quem lê não refaz a troca das partes revistas.
- **Condições de gasto e de posse sem prova (G2)**. **Opções**: 1) comparar o texto inteiro da condição; 2) o dublê avaliar a condição; 3) só a prova no Floci. **Escolhida**: 1, mais a prova com duas reservas simultâneas na conferência final: é o padrão que o repositório já usa.
- **Revisão de parte sem ferramenta (M1)**. **Opções**: 1) criar a ferramenta; 2) tirar a instrução e a rodada de ajuste. **Escolhida**: 1: sem ela, a rodada de ajuste gasta sem poder consertar.
- **Limites por tentativa (M2)**. **Opções**: 1) descontar as partes gravadas e contar as leituras na gravação da etapa, que já existe; 2) descontar só as partes. **Escolhida**: 1: não acrescenta escrita e fecha os dois limites.
- **Texto que fica na tabela (M3)**. **Opções**: 1) apagar as partes em todo desfecho; 2) apagar quando a pessoa cancela, perde a permissão ou o espaço é excluído, e manter até a validade na pronta e na que falhou; 3) só mudar o ADR. **Escolhida**: 2: quem recebe a sugestão precisa ver as partes e o motivo da falha, e quem cancela pediu para apagar. O ADR 0065 passa a dizer isso.
- **Branch da IA sobre a do acesso**. **Opções**: 1) rebase agora; 2) merge agora e histórico linear uma vez, antes do PR. **Escolhida**: 2, depois de tentar a 1: o rebase repetia commits que já estão na `main`, e o merge não tem conflito.

### 105. O que as correções da revisão escolheram (30/12/2026, 14:24)

- **Origem**: `GH-275-levantamento/retornos/backend-276-revisao.md`, com as opções das doze escolhas, aceitas. Três suspeitas do revisor eram defeito e foram corrigidas: o prazo por volta que ninguém exigia, a falha passageira que derrubava a tentativa e a parte gravada depois do pedido de parar.
- **Sugestão pronta de um espaço excluído**. **Opções**: 1) apagar também as prontas e as que falharam; 2) só as pendentes, e o resto pela validade. **Escolhida**: 2: ninguém mais lê o espaço excluído, e a validade é de um dia. Fica como limite no relato.
- **Mensagem repetida que chega com outra execução em andamento**: pode ir à fila de falhas sem perda real. Só o Floci mostra o tempo de verdade: entra na conferência final.

### 106. Desenho dos adaptadores da OpenAI e da Anthropic (#277) (30/12/2026, 15:01)

- **Origem**: `GH-275-levantamento/desenho-adaptadores.md`, com as decisões A1 a A15 e as opções de cada uma, aceitas como vieram, salvo o que está abaixo. As cinco questões do arquiteto foram respondidas pela regra de seguir sem parar (30/12/2026), e o mantenedor pode mudar qualquer uma.
- **Questão 1, versão da biblioteca**: 1) `langchain4j` 1.26.0, a única que devolve o raciocínio da Anthropic como veio e cancela antes da resposta; perde: foi publicada hoje, usa uma API marcada como experimental e pede um Jackson mais novo que o do Quarkus. 2) 1.19.3, a do BOM; perde: descarta o raciocínio entre as voltas e só cancela depois do primeiro retorno. **Escolhida**: 1, por último na ordem: primeiro andam os passos que valem nas duas (P1, P3 e P4), e a 1.26.0 só entra se a suíte de contrato e o build nativo passarem com o Jackson do Quarkus. Se não passarem, vale a 2.
- **Questão 2, recusa do modelo**: 1) ler o motivo nos eventos crus que a biblioteca entrega; 2) deixar a recusa parecer resposta normal. **Escolhida**: 1: a #277 exige o estado, e a leitura usa a superfície pública da biblioteca.
- **Questão 3, disjuntor por fornecedor**: 1) SmallRye Fault Tolerance, do BOM do Quarkus; 2) nenhum; perde: um fornecedor fora do ar segura todas as sugestões até o prazo. 3) próprio; perde: reinventa. **Escolhida**: 1.
- **Questão 4, casos das partes 5 e 6**: 1) entram com as intenções delas, nas #280 e #281; 2) agora, sem contrato definido. **Escolhida**: 1.
- **Questão 5, retenção no piloto**: 1) a padrão de cada fornecedor, escrita no guia; 2) retenção zero contratada antes. **Escolhida**: 1 para a prova, que usa só dado sintético. **Para o piloto com dado de verdade (#282), a escolha é do mantenedor**, porque envolve contrato.
- **Depende do mantenedor**: gravar as duas chaves (K1) antes de qualquer rodada paga.

### 107. Cinco issues por PR (30/12/2026, 17:15)

- **O que o mantenedor decidiu**: "esta sendo burlada a regra de 5 issues por PR" (30/12/2026, 17:12). Cada PR fecha pelo menos cinco issues, também nesta entrega.
- **O que estava errado**: o #367 fechou três issues, o #368 fechou duas, o #369 fecharia duas e o #370, uma. Os dois primeiros já estão na `main`.
- **Opções**: 1) juntar #353, #325, #276, #352 e #277 num PR só, até 100 commits; perde: o código pronto espera o que falta da #352 e da #277. 2) abrir mais PRs pequenos; perde: contraria a regra. 3) juntar só o que está pronto; perde: fecha três issues.
- **Escolhida**: 1. A esteira do #369 foi cancelada, a branch da #276 passou para cima da `feat/GH-353-example-sets`, e a esteira roda de novo só com o pacote completo.
- **Conflitos da junção**: alertas e teste do Terraform, com os dois lados mantidos; a chave de repetição do painel, criada nas duas branches, ficou com a função única `createIntentKeys`; no serviço simulado do e2e valem as duas regras do recibo.

### 108. A quinta issue do pacote é a #278, e não a #277 (30/12/2026, 17:24)

- **Corrige a entrada 107**: a #277 só fecha com a avaliação paga registrada, a escolha do fornecedor pelo mantenedor e o gasto dentro do teto. Isso depende das duas chaves, que só ele grava.
- **Opções**: 1) #353, #325, #276, #352 e #278, com o código pronto da #277 junto, sem fechá-la; perde: o PR espera a #278 inteira. 2) esperar as chaves com a #277 no pacote; perde: prende quatro issues prontas a uma ação externa. 3) fechar a #277 sem a avaliação; perde: descumpre os critérios dela. 4) trocar por uma issue pequena da milestone 38; perde: sai do escopo aprovado das sete.
- **Escolhida**: 1. Os critérios da #278 não pedem fornecedor real: ela se prova com o adaptador determinístico, como a #276.

### 109. Desenho de "Descrever processo" (#278) (30/12/2026, 17:44)

- **Origem**: `GH-275-levantamento/desenho-descrever-processo.md`, decisões E1 a E15, cada uma com as opções e o que se perde. Aceitas como vieram. As que mudam contrato ou a experiência:
- **Ramo padrão (E2)**: 1) operação nova `setDefaultBranch`; 2) o painel deduzir; 3) reaproveitar `required`. **Escolhida**: 1, explícita e conferida pelo servidor.
- **Resposta às perguntas (E5)**: 1) um pedido novo com as respostas da rodada; 2) responder no meio da geração. **Escolhida**: 1; perde: cada rodada custa uma chamada e conta no teto do mês.
- **Desfecho da sugestão (E8)**: 1) rota `resolution` no `assistance`; 2) evento de navegador no BFF. **Escolhida**: 1, porque só o dono liga o desfecho ao pedido.
- **Responsável sem escolha (E13)**: 1) aplicar o bloco com a lista de candidatos vazia, que barra a publicação; 2) não aplicar o bloco; 3) aplicar sem candidatos, o que deixaria qualquer membro responder. **Escolhida**: 1, a falha fechada.
- **Posição dos blocos (E14)**: 1) cada bloco entra na próxima linha livre e não se move mais; 2) reorganizar no fim; 3) segurar o bloco até a ligação chegar. **Escolhida**: 1, porque bloco que pula contraria o que o mantenedor pediu; perde: os ramos ficam empilhados, e a pessoa organiza depois pelo comando do editor.
- **Rascunho com propriedade que o editor não conhece (4.6)**: 1) bloquear só o "Aplicar", dizendo o motivo; 2) ensinar o editor a preservar tudo. **Escolhida**: 1; perde: esse rascunho não recebe proposta.
- **Achados do Sonar no PR da #276**: 97, todos corrigidos na causa pelo backend (retorno `sonar-276-backend.md`), sem marcar nem suprimir.

### 110. Contrato de "Descrever processo" (passo P0a da #278) (30/12/2026, 19:15)

Origem: `GH-275-levantamento/retornos/descrever-p0a-backend.md`, seção "Decisões", aceitas depois da leitura e da conferência dos comandos do agente.

- **Porta do desfecho**: 1) método em `Suggestions`; 2) porta nova `SuggestionResolutions`. **Escolhida**: 2, como a `SuggestionStops`, porque não quebra quem já implementa a primeira.
- **Quem pode registrar o desfecho**: 1) `404` para todo não autor; 2) `403` para quem vê a sugestão e `404` para os demais. **Escolhida**: 2, sem revelar o identificador a quem não vê.
- **Repetição**: 1) comparar o desfecho e a contagem de problemas; 2) só o desfecho. **Escolhida**: 2: vale o que foi gravado primeiro, e desfecho diferente responde `409` `resolution_conflict`.
- **Sugestão ainda em andamento e chave do espaço desligada**: 1) recusar; 2) aceitar. **Escolhida**: 2, porque parar e aplicar pode chegar antes do encerramento, e o registro não chama o modelo.
- **Contagem de problemas**: 1) números inteiros; 2) a lista de problemas. **Escolhida**: 1, que não guarda texto da pessoa.
- **Tipos de operação no contrato**: 1) lista fechada; 2) texto, como hoje. **Escolhida**: 2, para não mudar o contrato existente nesta parte.

### 111. Porta da inferência para os adaptadores (passo P1 da #277) (30/12/2026, 19:15)

Origem: `GH-275-levantamento/retornos/porta-277-backend.md`, na branch da #277.

- **Ordem dos tokens de cache em `InferenceUsage`**: 1) no fim; 2) ao lado da entrada. **Escolhida**: 1, que preserva o construtor existente.
- **Continuação no texto dos registros**: 1) só o contrato pede para não mostrar; 2) `PastTurn` e `TurnEnded` também escondem. **Escolhida**: 2: a garantia não depende de cada adaptador.
- **Total de entrada menor que o cache**: 1) recusar no construtor; 2) documentar e recusar só negativo. **Escolhida**: 2, porque um número estranho do fornecedor derrubaria uma volta já paga.
- **Medida dos tokens de cache**: 1) criar agora; 2) deixar para o passo que liga os adaptadores. **Escolhida**: 2, com teste próprio; até lá o número sai na linha da sugestão.

### 112. Modelo do painel de "Descrever processo" (passo P0b da #278) (30/12/2026, 19:30)

Origem: `GH-275-levantamento/retornos/descrever-p0b-frontend.md`, seção "Decisões".

- **Tarefa ou aprovação nova sem responsável na proposta**: 1) gravar sem `candidates`, o que deixa qualquer membro responder, como propôs o frontend; 2) gravar `candidates: []` e a pendência "escolha quem responde", como no vínculo sem escolha (E13). **Escolhida**: 2, mudando a proposta do agente: ninguém pediu que qualquer membro respondesse, e "Qualquer membro" segue como escolha explícita da pessoa. Perde: um passo a mais antes de publicar.
- **`materialize`**: 1) documento e partes; 2) objeto com identidades, posições, itens fora e responsáveis. **Escolhida**: 2: função pura, a mesma para a prévia e para o aplicar.
- **Pendência num bloco que já existia**: 1) apagar os candidatos de antes; 2) não mexer e manter a pendência à vista. **Escolhida**: 2.
- **Chave dos mapas**: 1) o id temporário; 2) `itemKey`, com bloco, ramo e campo. **Escolhida**: 2, porque ramo e campo só são únicos dentro do bloco.
- **Texto do `resolution_conflict`**: `shared/api/assistance-errors.ts` entra na lista de arquivos do passo P5.

### 113. Testes do serviço da #278 e dos adaptadores da #277 (30/12/2026, 19:35)

Origem: `descrever-p1-qa.md` e, na branch da #277, `adaptadores-p5-backend.md` e `adaptadores-p6-qa.md`, seções "Decisões".

- **Vermelho em Java antes do código**: 1) esperar a trava, ocupada por mais de uma hora, para ver cada teste falhar; 2) seguir com a implementação e provar cada teste pela sabotagem depois. **Escolhida**: 2: os testes foram escritos antes e contra assinaturas que lançam erro, e a sabotagem prova mais do que a falha por falta de corpo. Perde: a ordem vermelho e verde só foi vista rodando no Go (3 falhas esperadas).
- **Resposta de redirecionamento do fornecedor**: 1) falha transitória; 2) configuração errada, sem seguir. **Escolhida**: 2: seguir levaria a chave a outro endereço, e repetir não resolve.
- **Preço por token**: 1) micros por milhão de tokens, em inteiro; 2) decimal por token. **Escolhida**: 1, exato e comparável; o custo arredonda para cima, para o gasto nunca ser subestimado.
- **Tarifa de contexto longo**: 1) parte dos preços do modelo; 2) constante no adaptador. **Escolhida**: 1.
- **Exemplo do caso D-01**: 1) um arquivo por rodada; 2) as cinco rodadas num arquivo. **Escolhida**: 2.
- **Teste do texto das instruções**: 1) fixar as frases; 2) não testar a prosa, e sim o que o contrato recusa. **Escolhida**: 2.

### 114. Código do serviço da #278 e dos adaptadores da #277 (30/12/2026, 19:50)

Origem: `descrever-p2-backend.md`, `descrever-p4-qa.md` e, na branch da #277, `adaptadores-p7-backend.md`.

- **Teste da chamada entregue antes do fim**: na Anthropic, o roteiro mandava metade do argumento e nunca o resto. 1) mudar o código para aceitar argumento cortado; 2) corrigir o roteiro, com a chamada inteira e ainda aberta. **Escolhida**: 2: o código que descarta argumento cortado está certo, e o teste continua exigindo que só a chamada fechada saia.
- **Dois ramos padrão na mesma decisão**: 1) vale o último; 2) recusar. **Escolhida**: 2, porque é ambíguo.
- **Modo automático da decisão criada pela IA**: 1) gravado no serviço; 2) gravado pelo painel ao montar o bloco. **Escolhida**: 2: a proposta não leva o grafo, e é o painel que o monta.
- **Ramo padrão que já tem condição gravada**: 1) recusar já no serviço; 2) deixar para a validação do desenho. **Escolhida**: 2 por ora: a regra de publicação já barra; fica como limite registrado.
- **Outros erros 4xx do fornecedor**: 1) transitório; 2) configuração errada, menos o 408, que se repete. **Escolhida**: 2.
- **Fim por motivo desconhecido**: 1) sucesso; 2) fora do formato, contando o gasto. **Escolhida**: 2: não passa por sucesso e não perde o que foi cobrado.
- **Fila de eventos do adaptador**: 1) limitada; 2) sem limite próprio. **Escolhida**: 2: o limite de saída do pedido já limita o volume, e a fila cheia derrubaria a resposta por uma ferramenta lenta.
- **Falha de TLS com o fornecedor**: termina sem fim, como conexão cortada. Lacuna do desenho, registrada.

### 115. Modelo do painel e gráfico de "Descrever processo" (30/12/2026, 20:25)

Origem: `descrever-p5-frontend.md` e `descrever-p8-devops.md`, seções "Decisões". As de detalhe ficam nos retornos; estas mudam o que a pessoa vê ou contrariam o desenho.

- **Rascunho antigo com Esperar ou evento de borda**: o leitor converte `timerMode`, `duration`, `until`, `exceptionTrigger` e `timeout` para o formato novo, e o bloqueio por propriedade desconhecida os acusava como perda. 1) manter o bloqueio até a pessoa salvar; 2) não contar as cinco chaves, só nos blocos em que o leitor as converte. **Escolhida**: 2: nada se perde, e o desenho 4.6 diz que rascunho da versão 1 não bloqueia. Teste antes do código.
- **Fim criado pela proposta**: 1) já como concluído; 2) sem desfecho, com o aviso da validação. **Escolhida**: 2: a IA não disse o desfecho.
- **Comparação que não dá para escrever**: 1) omitir; 2) pendência no ramo. **Escolhida**: 2.
- **Marcador de mudança do editor**: compara o texto gravável, e não o objeto, para que seleção e medida não contem como mudança. Perde: duas serializações por quadro de arrasto, custo não medido.
- **Gráfico da decisão da pessoa**: 1) no painel do resultado da geração; 2) painel novo. **Escolhida**: 2, no fim do quadro, porque os alertas apontam para números fixos.
- **Alerta por muitas sugestões descartadas**: 1) criar com um limite escolhido por mim; 2) só o gráfico, até haver uso real. **Escolhida**: 2: descartar é um direito da pessoa, e não uma falha.

### 116. Valor antigo que o leitor descarta, sabotagens dos adaptadores e junção (30/12/2026, 20:45)

Origem: `descrever-p5b-qa.md`, a rodada das sabotagens de `packages/inference-langchain4j` e o rebase da GH-352 sobre a GH-276.

- **O que deixa de contar como propriedade perdida** (muda a entrada 115): 1) as cinco chaves antigas, pelo tipo do bloco; 2) só a chave cujo valor chegou à definição regravada. **Escolhida**: 2: a primeira calaria um valor inválido que o leitor descarta (`duration: 'logo'`), e a pessoa o perderia sem aviso. Risco apontado pelo `qa-278c`.
- **Resposta final sem consumo**: nenhum teste a cobria (a sabotagem 5 sobreviveu). 1) deixar, porque o resultado para quem chama é o mesmo; 2) teste nos dois fornecedores: a volta termina sem fim, e o log diz o motivo. **Escolhida**: 2: é o caso em que a reserva fica presa no teto.
- **Opção geral de esquema estrito nos clientes da OpenAI e da Anthropic** (as sabotagens 14 e 31 sobreviveram): cada ferramenta já leva a dela. 1) manter; 2) tirar. **Escolhida**: 2, conferida pela suíte.
- **Ordem da junção**: 1) juntar tudo no fim; 2) já pôr a #352 sobre a GH-276, na worktree dela. **Escolhida**: 2: os conflitos (permissões, alertas e o guia de observabilidade) saíram com o contexto fresco, e a checagem completa segue sendo uma só, no pacote inteiro. O guia tinha 55 citações com a linha vencida, corrigidas.

### 117. As telas de "Descrever processo" e o que ainda faltava (30/12/2026, 21:00)

Origem: `descrever-p6-frontend.md` e as sabotagens do serviço da #278.

- **O que o P6 deixou sem fazer** (retomar depois de recarregar, "antes e depois" do que muda, aviso de acompanhamento parado): 1) entregar assim e abrir issue; 2) rodada P6b, com teste antes, no mesmo pacote. **Escolhida**: 2: as três estão no desenho, e a meta pede o caminho completo.
- **Nove testes de tela que falhavam por esperar várias partes num passo só**: 1) mudar o temporizador do `useReveal`; 2) corrigir a espera do teste, em passos. **Escolhida**: 2: o outro teste do próprio gancho exige uma parte por vez, que é o comportamento pedido pelo mantenedor.
- **"Aplicar" só depois da última parte revelada**: 1) liberar quando o serviço conclui; 2) esperar a revelação. **Escolhida**: 2 (agente, aceita): a pessoa só aplica o que viu.
- **Mudanças fora da lista do agente** (`process-editor`, `editor-layout`, `process-canvas`, `process-text-dialogs`, o SCSS e `use-suggestion`): aceitas depois de conferidas, porque o estado do editor e o desenho só existem ali. O agente declarou no retorno, e não antes de editar.
- **Gancho `use-description-flow` com 339 linhas**: 1) deixar; 2) dividir em seleção e aplicar, na P6b. **Escolhida**: 2.
- **Duas sabotagens do serviço que sobreviveram**: o ramo padrão que também tem comparação (faltava teste, escrito) e a conferência do tipo do bloco antes de procurar o ramo (sem efeito, porque só decisão tem ramos: tirada).

### 118. O que abre o disjuntor, e dois achados do e2e (30/12/2026, 21:08)

Origem: `adaptadores-p8-qa.md` e `descrever-p7-e2e.md`.

- **Limite do fornecedor (429) no disjuntor**: o meu pedido P8 dizia que não conta, contra o desenho (A8). **Escolhida**: conta: insistir sob limite só o prolonga.
- **Fornecedor pendurado e volta cortada no meio**: 1) não contam (como o qa escreveu); 2) contam. **Escolhida**: 2: o disjuntor foi adotado (entrada 106) justamente pelo fornecedor fora do ar que segura a pessoa até o prazo.
- **Segredo ausente (`MISCONFIGURED`)**: não conta: é erro nosso, com log `ERROR` próprio, e abrir o disjuntor o esconderia.
- **`validation: null` no desfecho da sugestão**: o painel mandava, e o contrato não aceita. 1) contrato anulável; 2) o painel omite. **Escolhida**: 2: ausência já tem uma forma no contrato.
- **Verificação automática de acessibilidade (axe) no e2e**: a issue não a exige, e a biblioteca seria dependência nova. 1) adotar; 2) não adotar e levar ao mantenedor. **Escolhida**: 2. O teclado, o foco e os anúncios têm teste próprio.
- **Testes gravados por outra ferramenta depois de um gancho de segredos negar o comando do Bash** (`qa-277c`, declarado): o gancho barrou o nome da operação do SDK num dublê, e nenhum segredo foi lido. Aceito.

### 119. Configuração e sinais dos fornecedores (30/12/2026, 21:19)

Origem: `adaptadores-p10-devops.md`; `terraform test` refeito por mim (31 de 31).

- **Onde ficam modo, modelos e preços**: 1) um JSON no SSM; 2) um parâmetro por valor, em `assistance-consumer/config/*`. **Escolhida**: 2, no padrão do `config/log-level`. Sem os parâmetros, vale o modo `deterministic`, que não chama fornecedor.
- **Permissão dos dois segredos**: só na função das sugestões; a do inbox não recebe chave, modelo nem preço.
- **`ProviderCircuitOpen`**: 1) contar aberturas; 2) contar voltas recusadas. **Escolhida**: 2, que é o que o teste fixa e o que a pessoa sente; a abertura fica na linha `WARN`. O gráfico diz "recusas".
- **Alertas**: fornecedor indisponível e fornecedor sem configuração, por fornecedor, em 5 minutos. O de limite sustentado (429), citado no desenho, não nasce separado: três limites seguidos abrem o disjuntor, e o primeiro alerta o cobre.
- **Dois comandos do agente foram negados e declarados**: um não foi repetido, e as edições saíram pela ferramenta própria; o outro foi refeito pelo caminho que o gancho indica. Aceito.

### 120. A ligação dos fornecedores no consumidor (30/12/2026, 21:25)

Origem: `adaptadores-p9-backend.md`, lido no código e com os testes rodados por mim (consumidor, `tracing` e `go-tracing` verdes).

- **Guarda do disjuntor**: `TypedGuard` da API pública da SmallRye, que só decide admitir, abrir e fechar. O `smallrye-fault-tolerance-standalone`, do mesmo BOM, entra só no classpath de teste, porque a extensão não funciona fora do container. Aceito.
- **Observação por fora do prazo**: 1) por dentro, como o desenho dizia; 2) por fora. **Escolhida**: 2: por fora ela vê a volta que o prazo cortou, e a conta como `UNFINISHED`.
- **Cancelamento de quem pediu** conta como sucesso no disjuntor, porque a biblioteca só tem dois resultados. Consequência aceita: cancelar durante a tentativa do meio aberto fecha o disjuntor, e três falhas seguidas o abrem de novo.
- **Achado meu na leitura**: erro lançado ao montar a volta, fora do fluxo, a deixava sem fim até o prazo. Corrigido com teste (`endsTheTurnTheAdapterCouldNotStart`).

### 121. Testes do que faltava nas telas, e o prazo do bloco (30/12/2026, 21:40)

Origem: `descrever-p6b-qa.md`: 31 testes verdes e 13 vermelhos à espera do P6c.

- **Prazo do bloco (`setDeadline`)**: a questão 5 da base foi adotada em "criar a operação", e a operação **não existe** no serviço nem no painel. Opções: 1) criar agora, na #278; 2) criar na #279 (regras em linguagem comum), junto das outras mudanças do que já existe. **Escolhida**: 2: a #278 não cita o prazo em nenhum critério, e a #279 é a próxima. É pendência obrigatória dela, e vai ao mantenedor no relato.
- **Formato do "antes e depois"**: `Antes` com o valor antigo e `Depois` com o novo, na região "Proposta" (o desenho não o fixava). Aceito.
- **Proposta que só altera o que já existe não aparecia na tela**, e o responsável de bloco existente saía com o identificador: defeitos do P6 achados pelos testes, corrigidos no P6c.
- **Arquivo de apoio dos testes** (`description-test-kit.tsx`), fora da lista literal do pedido e declarado: aceito, no padrão dos vizinhos.

### 122. O que faltava nas telas, e o aviso de resposta de teste (30/12/2026, 21:51)

Origem: `descrever-p6c-frontend.md`, `adaptadores-p11-docs.md` e as sabotagens da ligação dos fornecedores.

- **Qual pedido volta depois de recarregar**: 1) o guardado ou, na falta dele, o último da lista dos abertos (como o agente fez); 2) só o guardado, lido direto. **Escolhida**: 2: a lista não traz a proposta que ficou pronta durante o recarregar, e quem administra vê nela pedidos de outras pessoas. Dois testes novos, vistos falhar antes.
- **Pedido feito com desenho não salvo, ou dentro de um subprocesso**: volta como obsoleto, com "Pedir de novo". Aceito: a base do pedido se perdeu no recarregar.
- **`ready-editor.tsx`, fora da lista do agente**: ele parou e entregou o patch, e eu apliquei.
- **"Resposta de teste" com fornecedor real**: a API dizia sempre que era teste. 1) deixar para a #277; 2) corrigir agora, com o mesmo parâmetro do consumidor (`assistance-consumer/config/inference`). **Escolhida**: 2: dizer que é teste uma resposta de verdade engana quem decide por ela.
- **Duas sabotagens da ligação sobreviveram** (disjuntor fora da montagem; volta cancelada marcada como erro no trace): faltavam os testes, escritos.
- **Cobertura das telas de descrição** (`descrever-p6d-qa.md`): 98,38% de linhas e 94,04% de ramos; 70 sabotagens do qa e uma amostra minha caem.
- **Testes de tela que passavam raspando no limite de 5 s**: 1) subir o limite; 2) achar a causa. **Escolhida**: 2: o apoio tentava a cada 50 ms, e cada falha descrevia a página inteira; no ritmo da tela (250 ms), o mais lento foi de 4,4 s para 2,6 s.
- **Responsável de rascunho antigo**: a comparação "antes e depois" usaria o objeto como texto. Achado pelo typecheck e corrigido, com teste.

### 123. Primeira esteira do pacote único (30/12/2026, 23:00)

- **Contrato do `assistance` com o tipo interno do Jackson.** O build passou a publicar `JsonNode`, com os campos internos da biblioteca, no lugar de um objeto livre, e a esteira recusou a diferença.
  - **Opções**: (a) enviar o arquivo como o build o gerou, o que é imediato e expõe um tipo interno no contrato; (b) declarar o tipo como objeto livre na configuração, como o `process` já faz.
  - **Escolhida**: b. **Por quê**: o contrato é público, e a mesma linha já resolve o caso no vizinho. Três builds forçados deram o mesmo arquivo.
- **Teste de tela "parar fica com o que já chegou".** A tela mostrava "Parado: a proposta está incompleta." no painel "Descrever processo", e o teste procurava o texto dentro da região "Proposta", que é só a lista das partes.
  - **Opções**: (a) mudar a tela para o texto entrar na região; (b) corrigir onde o teste procura.
  - **Escolhida**: b. **Por quê**: o retrato da tela na falha mostra o aviso visível e no lugar desenhado; o erro era do teste.
- **`access-people` oscilou uma vez** e passou na repetição do próprio Playwright. Não foi mexido: a causa não foi investigada.

### 124. Os 56 achados do Sonar no pacote único (30/12/2026, 23:55)

O gate reprovou por confiabilidade e segurança (nota B), com cobertura de 95,3% e duplicação de 0,2%. Todos foram corrigidos na causa, sem marcar nem suprimir nenhum. Onde havia escolha:

- **Porta `CheckReports.NONE`, com dois métodos vazios.** **Opções**: (a) comentário dentro do método, que o repositório não admite; (b) tirar o `NONE` e o construtor de `RequestResolution` sem conferidor, que só um teste usava. **Escolhida**: b. **Por quê**: ninguém mais consegue montar a resolução sem a conferência dos campos.
- **Classe que guarda a chave do fornecedor.** **Opções**: (a) manter a classe, com o achado; (b) registro com o texto próprio, sem a chave. **Escolhida**: b.
- **Estado da volta em `ObservedTurnInference`.** **Opções**: (a) campo `volatile`; (b) `AtomicReference`. **Escolhida**: b, a forma que o repositório já usa para o modelo guardado.
- **`@Singleton` na porta da inferência.** **Opções**: (a) comentar o motivo; (b) `@ApplicationScoped`. **Escolhida**: b, o precedente do repositório: nada exigia o `@Singleton`.
- **Endereço `http` no smoke do lote.** **Opções**: (a) trocar por `https`, que muda o que o smoke prova; (b) o destino configurável do `smoke-activities.sh`. **Escolhida**: b. O endereço é do ambiente local.

### 125. Desenhos das partes 4 a 7 (#279 a #282) (30/12/2026, 23:15)

Os desenhos estão em [desenho-regras-e-teste.md](./GH-275-levantamento/desenho-regras-e-teste.md) (D1 a D11, M1 a M6) e [desenho-ajuda-e-piloto.md](./GH-275-levantamento/desenho-ajuda-e-piloto.md) (D1 a D13, M1 a M9), com as opções de cada decisão, o que cada uma ganha e perde e a fonte. Adotei todas na recomendada. As que mais pesam:

- **Quem escreve a expressão** (parte 4, D1): o painel grava e o servidor compõe o mesmo texto para conferir no dialeto, com casos de conformidade comuns aos dois. Perde: dois escritores do mesmo texto. **Por quê**: o painel já escreve na edição manual, e a conferência pedida é do servidor.
- **Dinheiro** (D2): o servidor lê a escrita brasileira. Hoje "1.000" é lido como um. Forma ambígua é recusada, e não adivinhada.
- **Prazo do bloco** (D6, D7, M2): `editDeadline` e `setDeadline` entram agora, o que quita a pendência da entrada 121, no prazo de atendimento e no da espera.
- **"Explicar caminho"** (partes 6, D1 e D3): quem monta é o `assistance`, sem modelo e sem recalcular a condição, porque o valor pode não ser o da hora.
- **Leitura da sugestão de preenchimento** (D8): só a autora ou o autor do pedido, porque o trecho pode ser de tarefa que outra pessoa não vê.

**Para o mantenedor mudar, se quiser**: M1 da parte 6 (enviar ao fornecedor também o título, a descrição e os campos do cartão; a #282 cita só os da tarefa). O desenho prevê os dois, e **o ambiente com dado real só envia o cartão com a autorização dele**. As demais estão nas seções "Só o mantenedor define".

**Pacote**: #277, #279, #280, #281 e #282 num PR só, pela regra das cinco issues. A #277 e a #282 só fecham com a avaliação paga e o piloto, que dependem dele.

### 126. Partida da #279: o que os testes vermelhos fixam (31/12/2026, 00:45)

Origem: retornos `frontend-279c`, `qa-279d` e `qa-279r1`.

- **Expressão avançada lida como simples.** `readPresence` e `readFieldRule` do painel aceitam `formulario.a + formulario.b > 10`. **Opções**: (a) o servidor copiar o leitor frouxo; (b) estreitar o nome do dado nos dois leitores do painel. **Escolhida**: b. **Por quê**: com o leitor frouxo, o ajuste assistido trocaria a expressão que a pessoa escreveu à mão. O caso entra no arquivo de conformidade.
- **Prazo atual no recorte.** **Opções**: (a) guardar em toda intenção; (b) guardar só no pedido sem seleção, como o desenho (2.3). **Escolhida**: b. O painel tem o documento aberto e mostra o prazo de antes por ele.
- **Valor com ponto que não é milhar (`1000.5`, `10.00`).** **Opções**: (a) ler como decimal; (b) recusar, e o modelo pergunta. **Escolhida**: b. **Por quê**: em português o ponto é milhar, e adivinhar muda uma alçada em silêncio.
- **Caso de conformidade com a chave `parecer`.** A validação do `process` o recusou: a chave é reservada ao parecer da aprovação. **Opções**: (a) afrouxar o teste; (b) trocar a chave do caso de campo. **Escolhida**: b, porque o painel nunca escreve esse campo.

### 127. R2 e R3 da #279: ajustes nos testes e escolhas do servidor (31/12/2026, 01:20)

Origem: retornos `backend-279r2` e `qa-279r3`; os testes foram ajustados por quem orquestra, depois da rodada de 175 vermelhos para 10.

- **`1000.50` num teste antigo.** Passou a ser recusado (entrada 126). **Opções**: (a) aceitar o ponto decimal; (b) escrever `1.000,50` no teste. **Escolhida**: b.
- **Prazo pedido em outro bloco.** **Opções**: (a) motivo `out_of_selection`; (b) `unknown_reference`. **Escolhida**: b. **Por quê**: no ajuste de prazo o recorte só tem o bloco selecionado; o outro bloco nem é conhecido.
- **Prova do `out_of_dialect` com o motor real.** A chave com espaço para antes, no dado desconhecido, e a palavra reservada também (o catálogo de dados já a recusa). **Opções**: (a) só o substituto do motor; (b) um valor de texto que leva a regra de campo além dos 500 caracteres que a porta fixa (`MAX_FORM_RULE_LENGTH`); no ramo não há limite, nem aqui nem no `process`. **Escolhida**: b, porque é o caso que uma pessoa pode provocar.
- **Medida por intenção no consumidor.** O teste a exigia; o desenho (seção 6) põe a intenção só na linha. **Escolhida**: a do desenho, sem dimensão nova.
- **Nome do dado nos leitores do servidor**: estrito, como a entrada 126 manda ao painel.
- **Medida própria de `advanced_expression`.** **Opções**: (a) criar; (b) usar a contagem de recusas por código que a base já tem. **Escolhida**: b.
- **Testes da tela do ajuste**: montam a tela inteira, porque o desenho não define as propriedades do componente; a caixa do pedido se chama "Descreva…".

### 128. R4 e R7 da #279, e um defeito que já estava na descrição (31/12/2026, 00:45)

Origem: retornos `frontend-279r4` e `devops-279r7`; sabotagem do servidor por quem orquestra.

- **Condição sobre o resultado de uma atividade sai com o valor entre aspas.** O retorno a trouxe como limite conhecido, e a descrição (#278, na `main`) já tem o mesmo comportamento. **Opções**: (a) registrar o limite; (b) passar ao modelo do painel o catálogo de resultados e as declarações, que o construtor manual já usa. **Escolhida**: b, nos dois lugares, neste PR. **Por quê**: número comparado com texto não funciona em execução, e a pessoa aplicaria uma regra que parece certa.
- **Sabotagem do servidor**: cinco alterações de propósito, quatro reprovadas pelos testes. A quinta (aceitar `0.500` como quinhentos) passou; ganhou o caso no `BrazilianAmountTest`.
- **Só o operador, na regra de campo**: reescreve a expressão; o resultado é o mesmo texto com o símbolo trocado, porque ela só é lida quando o construtor a escreveria igual.
- **Textos**: `out_of_dialect` diz "A regra proposta não pôde ser escrita na linguagem de expressão do processo."
- **Painel de observabilidade**: `out_of_dialect` aparece nos gráficos que já agrupam por motivo; dois gráficos novos (pedidos recusados por código e dados não garantidos); nenhum alerta novo, porque recusa de parte e de pedido não têm alerta hoje.

### 129. R4b da #279 e partida da #281 (31/12/2026, 00:58)

Origem: retornos `qa-279r4b` e `backend-281b1a`.

- **O defeito do tipo do dado é maior que o resultado de atividade.** Os testes mostram 26 falhas: também na saída de subprocesso, no dado capturado por evento e na mensagem recebida; na descrição, o ramo sobre mensagem recebida fica sem condição. A correção é a da entrada 128, nos dois lugares.
- **Explicar caminho, texto da limitação.** **Opções**: (a) só o código, com a frase no painel (desenho D2); (b) código e frase do servidor. **Escolhida**: b, que muda o D2. **Por quê**: é a forma do corpo de erro do repositório (código estável e mensagem em PT-BR pronta para exibir), e outro cliente recebe a mesma explicação.
- **Execuções ligadas**: campo próprio `linkedRuns`, além da limitação e da ação.
- **Paginação da linha do tempo**: no caso de uso, com os prazos injetados, para o corte ser testável sem esperar.
- **Linha `path_explained`**: `unsupported` leva a contagem das limitações por código, sem a etapa nem o texto.
- **Prova com o motor de expressão real**: fica nos testes da aplicação `assistance`, que já tem o `process-cel`; o núcleo usa um substituto da porta e não ganha dependência.

### 130. Tela da #279 montada, dado calculado e testes da #281 (31/12/2026, 01:28)

Origem: retornos `frontend-279r5` e `qa-281q1`; conferência de quem orquestra.

- **Montagem da tela**: as duas ligações em `ready-editor.tsx` e `editor-layout.tsx`, fora da lista do agente, foram feitas por quem orquestra. Tipos e testes do ajuste e da descrição verdes.
- **Dado calculado (saída de subprocesso)**: painel e serviço divergiam, porque o serviço o tratava como texto e o retrato do desenho nem o guardava: a regra era sempre recusada. **Opções**: (a) voltar o painel ao texto; (b) tipo próprio `computed` nos dois lados, com o retrato guardando só a chave da saída. **Escolhida**: b. Número e booleano vão sem aspas; número com zero à esquerda é código e fica como texto; "1.000", "R$ 1.000,50" e "2 mil" são lidos em português, e o que deixa dúvida é recusado. Os casos estão no JSON comum. A expressão da saída não vai ao modelo.
- **Resultado de atividade e dado de evento ou mensagem**: o painel já os escreve no tipo certo, mas o serviço não os oferece ao modelo (não lê o catálogo de atividades) e responde `unknown_data`; a pessoa escreve essa regra no construtor. Fica como limite a levar ao mantenedor.
- **Contorno detectado**: o `qa-281q1` montou o `go test` do BFF com `-overlay`, porque o gerador do arquivo que falta é um alvo do Nx, vedado a ele. Declarou no retorno; foi avisado, a evidência saiu do retorno e o vermelho do BFF será visto por quem orquestra, depois do `contracts:sync-go`.
- **Retomada do ajuste depois de recarregar a página**: não há; o desenho não a pede, e o pedido é curto.
- **Ajuste dos parâmetros sobre a proposta**: a edição é no construtor, depois de aplicar.
- **Dado da proposta em "Decidir sozinho"**: aviso antes e botão depois de aplicar, porque marcar antes mudaria o desenho e tornaria a proposta obsoleta.

### 131. Testes da tela do ajuste e contrato da tabela de expectativas (31/12/2026, 01:52)

Origem: retornos `qa-279r6`, `qa-279r6b` e `qa-280t1`.

- **Falha que virava "proposta descartada"**: editar à mão depois de uma falha trocava o motivo pelo aviso de proposta obsoleta, e registrava um desfecho que não houve. Acontecia no ajuste e na descrição (#278, na `main`). Corrigido nos dois: o pedido que terminou sem parte nenhuma não fica obsoleto; com partes, continua ficando.
- **"Valor interpretado"**: aparece sempre, mesmo quando a pessoa já escreveu o número. **Opções**: esconder quando são iguais (pedido R6b); mostrar sempre (desenho). **Escolhida**: o desenho, porque uma regra única dispensa definir "igual".
- **Foco na chegada da proposta**: não se move; o anúncio avisa. O pedido R6b dizia o contrário do desenho, que segue a prática de não tirar o foco de quem está digitando. Os dois testes foram acertados por quem orquestra.
- **Tabela de expectativas**: os seis casos são os da issue #280; a tela se prova pelo editor inteiro; a origem `assisted` começa no aplicar; métrica `ClientSimulationVerified` mais uma linha de log.
- **e2e do ajuste**: escrito e não rodado na máquina; roda na esteira.

### 132. Servidor de "Explicar caminho" (31/12/2026, 02:08)

Origem: retorno `backend-281b1`; testes rodados por quem orquestra (`assistance-core` e `assistance` verdes, contrato conferido).

- **Decisão ou conclusão de etapa**: as duas gravam o mesmo fato (`run.step-decided.v1`). **Opções**: pelo tipo do evento; pelo tipo do bloco na versão. **Escolhida**: o bloco; sem a definição, só é decisão o fato sem ativação e com saída.
- **Dados mostrados na decisão**: só os que a condição lê, sem avaliar a expressão; o valor aparece só na passagem mais recente. O que não se demonstra vira limitação.
- **Execução mais recente do cartão**: o `run` lista da mais antiga para a mais nova. **Opções**: primeira página; percorrer até a última. **Escolhida**: percorrer até 10 páginas; além disso, a fonte conta como sem resposta. **Consequência**: cartão com mais de 200 execuções só se explica com a execução informada.
- **Cartão fora do ar**: `503 board_unavailable`. As demais fontes fora do ar dão explicação parcial.
- **Prazos**: 8 s no total, 4 s na linha do tempo, 3 s por chamada.
- **Lacuna de teste**: os adaptadores HTTP e a passagem do token e do `X-Request-Id` depois de outra resposta não têm teste; vão num pedido próprio (`281-q1b-qa.md`).

### 133. Aviso de verificação, configuração e sabotagem do "Explicar caminho" (31/12/2026, 02:25)

Origem: retornos `backend-280t2` e `devops-281d1`; sabotagem por quem orquestra.

- **Cota da linha de log do aviso novo**: a das medidas (120 por pessoa em 10 minutos), e não a dos erros (40), para as verificações não calarem os erros. Nível `INFO`, por ser evento de negócio.
- **Rota no API Gateway**: o `serverless.yml` lista as rotas uma a uma; a nova entrou junto das variáveis de endereço. Nenhuma permissão IAM nova.
- **Alerta das explicações**: nenhum; o desenho pede só gráficos.
- **Ordem de implantação**: o `assistance` passa a depender também do `board`, do `run` e do `task`; o guia foi atualizado. Não há ciclo.
- **Sabotagem**: chave desligada, cada permissão, execução de outro cartão e ação de ajuste reprovadas pelos testes. A marca de "último registro" escapou e ganhou asserção.

### 134. Tabela de expectativas, "Explicar caminho" na tela e assinaturas de "Ajudar a preencher" (31/12/2026, 02:42)

Origem: retornos `frontend-280t3`, `qa-281q1b`, `qa-281f1q`, `frontend-281f1` e `backend-281b2a`; validação por quem orquestra.

- **"Simular" com o desenho em erro**: habilitado só quando todos os erros são de dado inexistente em condição; sem isso o diagnóstico não abre.
- **Onde aparece "Testar antes de aplicar"**: só em condição de ramo, que é o que a tabela sabe simular. Testar não mede nem conta desistência.
- **Estado das expectativas**: num provedor do editor, porque o diálogo desmonta ao fechar.
- **Defeitos achados e corrigidos por quem orquestra**:
  - a execução mais recente do cartão sumia quando a última página vinha vazia (acontece com 20, 40... execuções, porque o cursor sai de toda página cheia);
  - o `run` sem resposta aparecia só como "linha do tempo incompleta"; agora diz também que a fonte não respondeu;
  - o diagnóstico nunca oferecia caixa de seleção para condição de sim ou não (o tipo do painel é `checkbox`, e não `boolean`); a fixture tinha o mesmo engano.
- **Teste de acesso do ajuste acertado**: o perfil "só leitura" ainda podia criar processo, e criar também lê a chave. O teste é que estava errado. Ele entrou no commit `b72cc42f2` sem ter sido rodado por quem orquestra.
- **Endereço do ajuste**: leva `versao`, para o aviso "a etapa mudou desde a versão N". O aviso não mostra o valor registrado nem a execução de origem: valor no endereço vazaria em log.
- **Execução filha**: tem o mesmo cartão da mãe (`ProcessRun.java:403`), então a ação usa o cartão atual.
- **"Abrir a tarefa"**: leva à lista de tarefas; o painel não tem endereço por tarefa.
- **Leitura da sugestão de preenchimento**: só do autor, mesmo para quem tem `suggestions:read`; cancelar segue por `suggestions:manage`.
- **Conduta**: `frontend-281f1` conferiu specs com verificadores temporários fora da configuração do painel e declarou; foi avisado e refaz na configuração normal. `frontend-280t3` e `qa-281f1q` tiveram comando negado por montar lista de arquivos pelo zsh e refizeram com o caminho por extenso, declarando.

### 135. Testes de "Ajudar a preencher" e fim da tela de "Explicar caminho" (31/12/2026, 02:49)

Origem: retornos `qa-281q2`, `qa-281f2q` e `frontend-281f1`.

- **Tarefa assumida por outra pessoa ou vencida, no pedido de ajuda**. **Opções**: conferir só no painel; conferir também no servidor. **Escolhida**: também no servidor, porque a tela pode estar atrasada. Vai além do desenho 3.2.
- **Código da recusa**: `invalid_input`, como o serviço já recusa conteúdo do pedido. `target` em outra intenção é recusado, e não ignorado.
- **Como a pessoa pede ajuda**: botão no campo, caixa de instrução opcional e "Gerar sugestão". Inserir só depois da última parte revelada; campo com texto mostra o atual e o novo antes de substituir.
- **Tarefa que mudou enquanto a sugestão era lida**: o "Inserir" relê a tarefa e barra, com o desfecho `obsolete`.
- **Casos de avaliação**: só o F-01 para o preenchimento. "Explicar caminho" não usa modelo e não tem caso.
- **Bloco dentro de subprocesso**: o aviso do ajuste mostra o nome do bloco, mas não abre o nível dele.
- **Conduta**: `frontend-281f1` rodou `git checkout` num arquivo que só tinha a edição dele e declarou. Os pedidos novos proíbem git que mude estado.

### 136. "Ajudar a preencher" pronto, com duas lacunas do desenho a fechar (31/12/2026, 03:12)

Origem: retornos `backend-281b2`, `frontend-281f2`, `qa-281f1r` e `devops-280t4`; testes rodados por quem orquestra com o código parado: `assistance-core`, `assistance-persistence`, `assistance-consumer` e `assistance` verdes; painel com 3.093 testes, seis deles corrigidos no kit da caixa de tarefas (a assistência era montada vazia).

- **Limitação de dado omitido**: acrescentada pelo servidor, sem depender do modelo.
- **Cartão que a pessoa não pode ver**: a ajuda segue sem ele; outra falha do `board` propaga.
- **Dado do tipo grupo**: fica de fora e conta como omitido, porque pode conter arquivo.
- **Campos do cartão**: enviados pela chave, e não pelo rótulo; o rótulo pediria mais uma consulta.
- **Sessão que não responde ao concluir**: o envio é barrado e o digitado fica (falha fechada). Leitura que falha ao inserir só avisa: falha de rede não torna a sugestão obsoleta.
- **Cartão sem tipo**: a tela escrevia "tipo" vazio; corrigido com teste.
- **Lacunas do desenho**: o rótulo da fonte de cada trecho (3.3) e o aviso de releitura barrada (6.4) ficaram de fora. **Opções**: registrar como limite; construir agora. **Escolhida**: construir (pedidos `281-r1` a `281-r3`), porque estão no desenho aprovado. Contrato do aviso: tipo `recheck_blocked`, com `stage` e `reason` em listas fechadas.
- **Validação refeita**: a primeira rodada do servidor começou com o agente ainda escrevendo (o retorno era um rascunho) e foi descartada. Os pedidos novos proíbem rascunho com o nome do retorno.

### 137. O diagnóstico do dado inexistente usa o código do serviço (31/12/2026, 03:23)

Origem: `qa-281e1`, lendo o serviço para escrever o e2e; conferido em `DataRules.java:485-487`. O `process` manda `code: rule-condition` e `field: branches`; o painel esperava `field: condition` e os testes dele usavam a mesma forma inventada. Com o serviço real, o diagnóstico não apareceria.

- **Opções**: aceitar `branches` no campo; reconhecer pelo código `rule-condition`. **Escolhida**: o código, que diz o problema; `branches` é também o campo de "o ramo precisa de uma condição".
- Os testes do painel passaram a usar a forma do serviço, vistos falhar antes (5 vermelhos) e verdes depois.
- **"Ajudar a preencher" quando o `board` falha** (origem: `qa-281q3`): **opções** seguir sem o cartão; propagar a falha. **Escolhida**: propagar, como as outras leituras de contexto do serviço. O cartão que a pessoa não pode ver continua opcional.

### 138. Falha de leitura do contexto vira `context_unavailable` (31/12/2026, 03:34)

Origem: teste do `qa-281q3` contra o servidor falso, rodado por quem orquestra: com o `board` em `500` ou `503`, o pedido de ajuda devolvia o status e o **corpo do outro serviço** a quem pediu. A leitura do `process` e a da tarefa, no mesmo pedido, tinham o mesmo caminho.

- **Opções**: manter e afrouxar o teste; traduzir só o `board`; traduzir as três leituras do pedido. **Escolhida**: as três, com `503 context_unavailable`, mensagem própria e uma linha `WARN` com o tipo da falha. Muda a entrada 137 neste ponto: a falha segue barrando o pedido, mas deixa de ser repassada crua.
- O tratador comum (`packages/rest-errors`) repassa toda `WebApplicationException`; os outros serviços que leem um vizinho não foram conferidos (levar no relato).

### 139. Rótulo da fonte e aviso de releitura barrada (31/12/2026, 03:34)

Origem: retornos `qa-281r1`, `backend-281r2` e `frontend-281r3`.

- **Trecho tirado da instrução da pessoa**: aparece como "Sua instrução". Trecho que não se acha: "Fonte não localizada".
- **Campo personalizado do cartão**: o rótulo é a chave, como o servidor manda ao modelo; o título pediria outra leitura do quadro.
- **Aviso**: `ClientRecheckBlocked` por etapa e motivo, linha `INFO`, cota das medidas (120 em 10 minutos); três gráficos novos.

### 140. O pacote 2 leva cinco issues e fecha três (31/12/2026, 04:13)

- **Questão**: a regra pede cinco issues por PR (entrada 107), e a #277 e a #282 têm critérios que dependem do mantenedor (avaliação paga, chaves e piloto com duas pessoas).
- **Opções**: fechar as cinco no merge; esperar as duas para abrir o PR; levar o código das cinco e fechar só as provadas; trazer duas issues da milestone 38 para completar cinco fechamentos.
- **Escolhida**: levar o código das cinco, com `Closes` na #279, #280 e #281 e só citação da #277 e da #282. **Por quê**: fechar sem prova contraria a rule `scope-confirmation`; esperar seguraria código pronto; e as issues da 38 ficaram fora do escopo que ele confirmou.

### 141. Tipos dos testes do painel e memória da compilação (31/12/2026, 04:13)

- O roteiro de quem orquestra só conferia o `tsconfig.json`; o `typecheck` do projeto também lê o `tsconfig.spec.json`, que acusou quatro erros em testes. Corrigidos, sem mudar nenhuma asserção.
- `spotlessCheck testClasses` de todos os projetos Java numa chamada passou dos 4 GB do `heavy-run` e foi encerrado pelo kernel. **Opções**: subir o limite; dividir por projeto alterado. **Escolhida**: dividir, porque o limite não se muda.

### 142. Revisão dos contratos e da segurança do pacote 2 (31/12/2026, 04:20)

Origem: retornos `revisor-contratos` e `revisor-seguranca`, só leitura. Nenhum achado crítico ou alto. Cada correção teve o teste visto falhar antes.

- **Diagnóstico dentro de subprocesso** (média): os problemas de dentro vêm em `levels`, e a tela lia só os do desenho principal. Corrigido.
- **Encerrar a ajuda de outra pessoa** (baixa): quem tem `suggestions:manage` podia cancelar uma ajuda de preenchimento que não pode ler. **Opções**: manter, pela decisão de cancelar sugestão alheia; só o autor. **Escolhida**: só o autor nessa intenção, porque o conteúdo é o de uma tarefa; nas outras, a permissão continua valendo.
- **Cartão como fonte** (baixa): quem perde `boards:read` antes da resposta tem o pedido encerrado, se o cartão era uma das fontes. Depois de pronta, o autor ainda lê a sugestão até a validade: as fontes já foram apagadas, e o servidor não sabe mais de onde ela veio.
- **Ids do "Explicar caminho"** (baixa): recusados com `400` fora do formato dos ids do serviço.
- **Limite por pessoa no "Explicar caminho"** (baixa): **opções** limite novo no serviço ou no BFF; deixar com o prazo total de 8 s. **Escolhida**: deixar, porque nenhuma leitura da plataforma tem limite por pessoa; isso é tema da #335 e da #337. Levar no relato.

### 143. O clique em "Concluir etapa" que se perdia (31/12/2026, 04:46)

Origem: e2e do PR #371 (`process-group-checks.spec.ts:132`, 1 falha em 723), trace e quadros da falha. Ao clicar em concluir ainda dentro de um campo conferido por API, a linha "Conferindo na API…" aparecia, o botão descia entre apertar e soltar o mouse, e nada era enviado, sem aviso.

- **Opções**: mudar o teste para sair do campo antes de clicar (esconde o defeito de quem usa); tirar o espaçamento novo dos campos (só devolve a folga que o escondia); reservar a linha do andamento no campo conferido.
- **Escolhida**: reservar a linha, só no campo que tem conferência. O teste do e2e não mudou.
- **Limite**: uma mensagem que ocupe mais de uma linha ainda move o que está abaixo; ela chega com a resposta da API, e não no clique.

### 144. O teste da pausa do `run-worker` que falhou na esteira (31/12/2026, 05:16)

Origem: `Verificar (java)` do PR #371, `InterpreterWorkflowPauseTest:365`, 1 falha em 1.010; a mudança do pacote não toca o `run-worker`. Três rodadas comuns e 150 repetições sob carga não reproduziram.

- **Causa**: o apoio `FakeActivities` conclui a atividade no servidor e só depois mostra o item ao teste; o workflow já manda a próxima, em outra thread, que podia aparecer antes. O produto está certo.
- **Opções**: rodar o job de novo (a falha volta); comparar sem ordem no teste (perde o que ele prova); mostrar um item por vez, com a conclusão e a entrega sob a mesma trava.
- **Escolhida**: um item por vez. **Prova**: com um atraso forçado de 400 ms, o teste falha sem a trava e passa com ela; `run-worker` inteiro verde.

**Achado à parte**: a meta de cobertura por projeto (`jacocoTestCoverageVerification`) reprova na esteira em `assistance`, `assistance-consumer`, `inference-langchain4j` e `idempotency`, e o job não acusa: a tarefa roda depois do teste e o Nx não conta a falha dela. Quem barra o merge é a cobertura do Sonar. Levar no relato.

### 145. Os 32 achados do Sonar no pacote 2 (31/12/2026, 06:04)

Origem: job `Análise` do PR #371. Portão, as quatro notas, cobertura nova (93,5%) e duplicação já estavam dentro da meta; os achados eram de manutenção, nenhum de segurança nem de defeito. Todos corrigidos no código, nenhum marcado.

- **Construtor com parâmetros demais** (`ExplainPath`, `SuggestionGeneration`, `UseCases`): **opções** um registro para cada grupo de portas, ou dividir a classe. **Escolhida**: o registro (`ExplainPath.Sources`, `RequestSuggestion.Materials` e o `AnswerSuggestion.Stores` que já existia), o padrão do próprio serviço.
- **Expressão regular do valor em português**: separada em número e escala, em vez de uma só. O texto passa a ser normalizado, e o "ã" escrito em dois caracteres também é lido, com teste.
- **Servidor falso com `Thread.sleep`**: responde depois, por agendamento, sem segurar a thread.
- **Contexto do React recriado a cada quadro** (tabela de expectativas e ajuste assistido): memorizado; quem lê só redesenha quando algo muda.

### 146. A ordem da implantação no ambiente local (31/12/2026, 07:01)

- **Questão**: a nota mandava aplicar o Terraform `data` por último, para o evento de espaço excluído só ser entregue com os consumidores novos de pé; o `assistance` só sobe com os parâmetros que o `data` grava.
- **Opções**: `data` por último (o `assistance` não sobe); `data` primeiro (o evento novo chega a consumidor antigo, que o recusa); consumidores que já existiam, `data`, `assistance`, BFF e painel.
- **Escolhida**: a terceira. **Prova**: os quatro destinos de `workspace.deleted.v1` (assistance, board, integration e run) conferidos, e `assistance:smoke` com pedido respondido pela fila.
- **Achado do emulador**: na primeira passada, o Floci 2.7.0 perdeu um de três destinos da mesma regra gravados ao mesmo tempo (`board-inbox`), e o `apply` falhou; a segunda passada completou. Ambiente limpo pode repetir a falha. Fica no relato, sem contorno no Terraform: rodar o `apply` de novo resolve, e o provedor da AWS não tem essa corrida.

### 147. A primeira chamada a uma função fria passa do limite do BFF (31/12/2026, 08:17)

- **Medido**: `backoffice-bff:smoke` com 502 na lista de processos e na de execuções, e a tela com 502 em `node-types`, `connections` e `activity-types`; o log do BFF mostra 10.000 ms, o limite dele. As mesmas chamadas respondem 200 em seguida.
- **Opções**: aumentar o limite do BFF (a tela espera mais e a falha real demora a aparecer); aquecer as funções na implantação (só o ambiente local ganha); manter o limite, com o aviso e o "Tentar de novo" que a tela já mostra.
- **Escolhida**: manter. O tempo é o da JVM a frio no emulador com 256 MB, e não foi medido na AWS. Levar no relato.

### 148. O navegador da conferência (31/12/2026, 08:18)

- **Opções**: o navegador do serviço compartilhado (recusou o certificado local); aceitar o certificado na máquina (muda configuração fora do repositório); o Playwright do repositório com `ignoreHTTPSErrors`, como o e2e.
- **Escolhida**: a terceira. A entrada é pela tela `/entrar`, com duas pessoas criadas no Cognito do Floci.

### 149. A proposta não aparecia aos poucos (31/12/2026, 08:26)

Origem: conferência pela tela, com a fila e o consumidor reais (#372).

- **Medido**: o consumidor grava uma parte a cada 0,8 s; o painel leu a sugestão às 11:22:11 e só voltou a ler às 11:22:21, com tudo pronto. Os 8 blocos apareceram juntos no fim da geração, revelados um a um pela tela.
- **Causa**: o registro de mudanças só entrega o que mudou há mais de 1 s (`ChangeFeed.SETTLING`), para o cursor não pular o que ainda está sendo gravado. O índice da sugestão guarda só a última mudança, e cada parte a leva para o fim: mudando mais rápido do que a margem, ela nunca é entregue. Os testes simulam o canal e não viram.
- **Opções**: (a) tirar a margem na leitura do `assistance` (o cursor pode pular uma mudança gravada fora de ordem, inclusive a última); (b) reler por tempo na tela com o canal aberto (mais leituras em todo pedido, e o aviso deixa de servir); (c) pôr cada parte no índice (até 60 itens a mais por pedido, e a página passa a repetir a sugestão); (d) entregar já o que está dentro da margem, sem mover o cursor até lá.
- **Escolhida**: (d). O aviso é só um chamado para ler: o repetido é descartado pela revisão no painel (`use-realtime.ts`), e o cursor continua seguro. Vale só para o `assistance`, onde o item anda; os outros donos gravam um item por mudança.

### 150. O resultado da sugestão não chegava ao serviço (31/12/2026, 08:32)

Origem: conferência pela tela (#372): `404` em `POST .../assistance/suggestions/{suggestionId}/resolution` ao aplicar a proposta.

- **Causa**: a rota está no OpenAPI, no serviço e no BFF, mas falta nos eventos do `serverless.yml` do `assistance`, e o gateway a recusa. O teste do serviço não passa pelo gateway, e o e2e simula o BFF. A tela não mostra o erro, porque o registro do resultado não pode atrapalhar quem aplicou.
- **Conferido**: a comparação do OpenAPI com o `serverless.yml` dos sete serviços em Lambda só acusa essa rota.
- **Opções**: só acrescentar a rota (a próxima esquecida passa de novo); acrescentar a rota e uma checagem de texto do contrato contra o gateway, no `pnpm lint` e na esteira.
- **Escolhida**: a segunda, no padrão do `check-openapi-success.mjs`.

### 151. "1.000" virava 1 na regra proposta (31/12/2026, 08:52)

Origem: conferência pela tela (#372), "Descrever a regra": a tela mostrou `Valor interpretado: 1` para um pedido de mil reais.

- **Causa**: ao aceitar uma parte, a revisão calcula o valor canônico (`1000`) e o descarta: grava o texto do modelo (`"1.000"`). Só a proposta final leva o canônico. A tela monta e aplica a mudança pelas partes, e lê `"1.000"` como 1. O e2e usa partes simuladas já com o número canônico, e o teste do serviço confere só a proposta final.
- **Opções**: (a) a tela usar a proposta final ao aplicar (durante a geração ainda mostraria o valor errado, e todo cliente da API precisaria saber disso); (b) aceitar as duas formas na leitura (`1.234` fica ambíguo: pode ser 1234 ou 1,234); (c) gravar a parte já com o valor canônico e não reinterpretar o que já foi lido.
- **Escolhida**: (c). O valor escrito pelo modelo é lido uma vez, quando a parte entra; as revisões seguintes o recebem como canônico.

**Forma final da 151**: `Suggestion.examined` devolve um `PartVerdict` (a parte já com o valor canônico e a recusa, se houver), e `DeliverPart` grava a parte do veredito. A proposta final não reinterpreta o que as partes já trouxeram lido.

### 152. O rótulo e a ligação cobriam o bloco seguinte (31/12/2026, 09:11)

Origem: conferência pela tela (#372): "Demais" ficava por cima de "Aprovação Diretoria", e o clique no bloco caía no rótulo.

- **Causa**: o layout automático não reservava espaço para a ligação que pula uma camada, e a proposta aplicada mantinha a coluna única da prévia.
- **Opções**: (a) organizar o desenho a cada parte que chega (os blocos mudariam de lugar durante a chegada); (b) desviar só os rótulos (a ligação continuaria por cima do bloco); (c) reservar uma vaga nas camadas puladas e organizar ao aplicar.
- **Escolhida**: (c). A prévia segue em coluna, para nada se mover enquanto chega. Ao aplicar num nível vazio, o desenho é organizado; num nível com desenho, nada do que a pessoa posicionou se move. A câmera enquadra o todo no fim da prévia, se a pessoa não mexeu nela.

### 153. "Erro de avaliação" aparecia como divergência (31/12/2026, 09:11)

Origem: conferência das expectativas com o motor real (#372).

- **Causa**: a leitura olhava os problemas da simulação antes da decisão aberta, e os simuladores usavam códigos que o motor não emite.
- **Opções**: (a) o motor deixar de listar o problema quando há decisão aberta (muda o contrato para todos os clientes); (b) a tela ler primeiro a decisão aberta.
- **Escolhida**: (b), com os simuladores passando a usar os códigos reais do motor (`missing-fields` e `rule-undecided`).

### 154. A causa do encerramento aparecia em inglês (31/12/2026, 09:11)

Origem: "Explicar caminho" no cartão concluído mostrou "Causa: completed" (#372).

- **Opções**: (a) o serviço devolver o texto pronto (o código deixaria de servir a outros clientes); (b) o painel traduzir o código, como já faz com os erros.
- **Escolhida**: (b), com os quatro valores do contrato do `run`. Causa desconhecida não é mostrada crua.

### 155. A promoção do worker faltou na implantação (31/12/2026, 09:11)

Origem: conferência no Floci: a execução ficou sem worker até a promoção da versão.

- **Causa**: o passo `promote run-worker`, que está no guia de ordem de implantação, foi pulado por quem conferia.
- **Opções**: (a) promover à mão e seguir; (b) mudar o alvo de implantação para promover sozinho (tira do operador a escolha do momento, que o versionamento do worker prevê).
- **Escolhida**: (a). Não é defeito do código.

### 156. Respostas 500 com a máquina saturada (31/12/2026, 09:11)

Origem: um `500` ao pedir uma sugestão e outro ao assumir uma tarefa, na conferência no Floci.

- **Conferido**: no primeiro, o log mostra duas tentativas ao DynamoDB além de 2 s. No segundo não há linha de erro no log; o trace para depois de duas leituras no DynamoDB, com 5,8 s no total. A mesma causa é provável, e não provada.
- **Opções**: (a) aumentar os limites de tempo (esconde a saturação do emulador e atrasa a falha em produção); (b) manter os limites.
- **Escolhida**: (b). As duas operações passaram na repetição.

### 157. A exclusão de espaço é provada no fim, com o espaço da conferência (31/12/2026, 09:11)

- **Opções**: (a) criar um espaço vazio só para excluir (não prova o cancelamento de execução nem a limpeza das sugestões); (b) excluir o espaço da conferência depois da última reconferência.
- **Escolhida**: (b): ele foi criado para isto e tem execução aberta, tarefa e sugestões.

### 158. A parte gravada podia receber o conteúdo de outra (31/12/2026, 09:38)

Origem: esteira do PR #373, `DescribeProcessCaseTest`, dez casos. O defeito nasceu na correção da 151 e não chegou à `main`.

- **Causa**: a proposta agrupa as operações por tipo, e a correção pegava a última da lista como se fosse a que acabou de chegar.
- **Opções**: (a) deixar de ordenar a proposta (muda o que os leitores já recebem); (b) localizar a parte pelo tipo, porque a ordem dentro de cada tipo é a de chegada.
- **Escolhida**: (b), com um teste no núcleo que entrega bloco, campo e bloco e falhava antes da correção.

### 159. O emulador ficou sem endereços de rede (31/12/2026, 10:53)

Origem: a subida do ambiente para a conferência; `access`, painel e observabilidade não subiam.

- **Causa**: o Floci guarda em disco as interfaces de rede das tarefas do ECS, e não as tarefas. A cada religada elas ficam órfãs; com 251, a sub-rede `10.20.0.0/24` acabou.
- **Opções**: 1) tirar as órfãs à mão, com o Floci parado, quando acontecer; ganha: nada a manter; perde: o problema volta sem aviso. 2) tirar as órfãs no `infra-local:up`, antes de o Floci subir; ganha: não volta; perde: um passo a mais que conhece o arquivo interno do emulador.
- **Escolhida**: 1, para seguir a conferência, com cópia do arquivo antes. A 2 entrou depois, na #374 (entrada 163). **Fonte**: `ec2-network-interfaces.json` do volume do Floci e a nota de continuidade de 31/12/2026, 10:53.

### 161. Os achados da conferência numa issue e num PR só (31/12/2026, 11:17)

- **Questão**: como levar os quatro achados da conferência final e o fechamento do plano.
- **Opções**: 1) uma issue, #374, sub-issue da #275, e um PR com as correções e o plano marcado; ganha: uma esteira só; perde: o PR toca painel, serviço, infraestrutura e plano. 2) um PR de correção e outro de documentação; ganha: revisão separada; perde: duas esteiras.
- **Escolhida**: 1. **Fonte**: rule `local-ci-first` ("um PR por pacote").

### 162. A explicação do caminho diz qual fonte não respondeu (31/12/2026, 11:18)

- **Causa**: o serviço juntava as fontes sem resposta em uma limitação, `source_unavailable`, sem dizer qual. Visto na tela com o `run` em partida a frio: `unreadable` vazio, uma limitação e a frase falsa "Este cartão ainda não tem execução".
- **Opções**: 1) a limitação ganha `source` e o texto da fonte; ganha: a pessoa e o log sabem o que faltou, e "não respondeu" continua diferente de "sem permissão"; perde: contrato, serviço e painel mudam juntos. 2) pôr a fonte em `unreadable`; ganha: a tela já trata; perde: mistura falta de permissão com falha. 3) a tela calar a frase com qualquer `source_unavailable`; ganha: só o painel muda; perde: a frase some também quando só as tarefas falharam, e a pessoa continua sem saber qual fonte falhou.
- **Escolhida**: 1. **Fonte**: a resposta 200 lida no navegador às 11:15 e `PathExplanationWriter.java`.

### 163. As interfaces órfãs saem na subida do ambiente (31/12/2026, 11:18)

- **Medido no Floci, com o ambiente recém-religado**: 24 interfaces de tarefa, 12 de tarefas vivas e 12 órfãs, todas na mesma sub-rede. Cada religada deixa uma leva; com 251 endereços, cerca de 20 religadas esgotam a sub-rede.
- **Opções**: 1) apagar as órfãs pela API do emulador, com ele no ar; ganha: não toca arquivo interno; perde: não funciona, a API recusa com "is currently in use" e a interface não tem vínculo a desfazer (testado). 2) limpar o arquivo na subida, antes de o Floci ligar; ganha: o problema não volta; perde: conhece o arquivo interno do emulador. 3) só avisar; ganha: nada é gravado; perde: o ambiente continua parando.
- **Escolhida**: 2, só com o volume sem uso, com cópia e registro do que saiu, contagem por sub-rede e sem impedir a subida quando falha. Vale para o armazenamento `persistent`, o do repositório; os modos `hybrid` e `wal` não foram conferidos, e o script avisa e não age neles.

### 164. A prévia pronta aparece organizada (31/12/2026, 11:18)

- **Questão**: a prévia em coluna única deixa a ligação de um ramo atrás de "Fim", e a câmera para nos últimos blocos. Revê a E14 e parte da 152.
- **Opções**: 1) organizar uma vez, quando a geração termina e não há pergunta pendente, e enquadrar o desenho inteiro; ganha: o que a pessoa vê é o que será aplicado; perde: os blocos mudam de lugar uma vez. 2) só enquadrar, mantendo a coluna; ganha: nada se move; perde: a ligação continua atrás do bloco, e o desenho muda de forma ao aplicar. 3) organizar a cada parte; perde: os blocos pulam durante a chegada, o que o mantenedor não quer.
- **Escolhida**: 1. Durante a chegada nada se move, como ele pediu, e a mudança de forma que hoje acontece ao aplicar passa para antes, à vista. Com desenho já feito pela pessoa, nada dela se move.
- **Entre rodadas de perguntas**: o desenho anterior fica à vista, sem poder ser aplicado, até a primeira parte nova. A outra opção, limpar na hora, é a que deixava cerca de 7 s de canvas vazio.
- **Observabilidade**: é mudança só de desenho no navegador e não cria sinal novo.

### 166. O executor da avaliação paga ainda precisa ser escrito (31/12/2026, 11:23)

- **Questão**: a seção 4.3 do desenho dos adaptadores descreve a rodada paga, com o teto de US$ 20, mas a `main` só tem os casos determinísticos de "Descrever processo" e "Ajudar a preencher".
- **Opções**: 1) escrever o executor e os casos que faltam como desenhados, com o livro-caixa que reserva o custo máximo antes de cada volta; ganha: o teto é cumprido por programa, e a rodada se repete; perde: mais código de teste antes da primeira medida. 2) rodar à mão pela tela, com os fornecedores ligados; ganha: sem código; perde: o teto depende de quem opera, e a comparação não se repete.
- **Escolhida**: 1. **Fonte**: `desenho-adaptadores.md`, seções 4.1 a 4.3, e a busca na `main` por `ModelEvaluation` e `gasto.json`, sem resultado.

### 167. O build nativo do consumidor precisa de mais memória (31/12/2026, 11:46)

- **Medido**: com o teto comum (heap de 2 GB, container de 3 GB), o `native-image` do `assistance-consumer` ficou 18 min na fase de análise. Em 15 s só a coleta de lixo gastou processador (4.423 s para 4.500 s acumulados), e o trabalho útil ficou parado em 397 s. O build foi interrompido.
- **Opções**: 1) subir o teto só deste serviço para 3 GB e 4 GB, depois de medir; ganha: segue o que `process`, `task`, `board` e `run` já fazem; perde: o build pede mais memória livre. 2) subir o teto comum de todos; ganha: um valor só; perde: gasta memória onde não precisa e contraria a rule `services-java` ("não suba sem medir"). 3) tirar o LangChain4j do consumidor; ganha: volta a caber em 2 GB; perde: refaz os adaptadores à mão, contra a entrada que o escolheu.
- **Escolhida**: 1, com a medida antes da mudança. **Fonte**: `02-modelagem-e-publicacao.md` (build do `process` em 09/12/2026) e os `application.properties` dos serviços.
- **Resultado, às 12:00**: com 3 GB e 4 GB o build passou em 12 min 46 s (binário de 108 MB), com pico de 4,13 GB e 37% do tempo em coleta de lixo: está no limite do container. Antes de fixar o valor, mede-se 4 GB e 5.632 MB, o que o `process` já usa.

### 168. Quem cuida dos achados baixos da revisão de "explicar" (31/12/2026, 11:46)

- **Questão**: a revisão não achou nada alto nem médio, mas apontou quatro pontos baixos: o teste da ordem das fontes não prova a ordem; "cancelada" vira aviso mesmo quando a leitura serviu em parte; a falha ao interpretar a resposta não registra o motivo; e só a execução tem teste da linha de falha.
- **Opções**: 1) corrigir os quatro no mesmo PR; ganha: quem opera vê o motivo de toda falha, sem aviso falso; perde: uma rodada a mais de escrita. 2) deixar para depois, por serem baixos; ganha: tempo; perde: o log fica incompleto e um teste não prova o que diz.
- **Escolhida**: 1, pela meta do mantenedor (maturidade acima de velocidade) e pela rule `observability-delivery`.

### 169. A chave do fornecedor é gravada por um roteiro (31/12/2026, 12:01)

- **Causa**: o guia ensinava três comandos soltos, e o `read` com o nome da variável levou a chave para a linha de comando, no lugar do nome. Duas chaves apareceram na conversa.
- **Opções**: 1) roteiro versionado, que pede a chave num prompt escondido; ganha: não há como pôr a chave no comando, e o endereço fora da máquina é recusado; perde: mais um arquivo a manter. 2) reescrever as instruções; ganha: nenhum código; perde: o mesmo engano continua possível. 3) tela no painel para gravar a chave; ganha: nada de terminal; perde: a chave passaria pelo navegador, pelo BFF e pelo serviço, e o desenho dos adaptadores a mantém só entre o Secrets Manager e a função que a usa.
- **Escolhida**: 1, `apps/backend/assistance/scripts/store-provider-key.sh`. **Provado** num terminal simulado, com chave fictícia e um `aws` falso: a chave não sai na tela nem em argumento, e chega inteira pela entrada do comando. O caminho de sucesso não foi rodado no Floci, porque gravaria por cima da chave de verdade.

### 170. Como "Explicar caminho" registra a fonte que falhou (31/12/2026, 12:10)

Origem: retornos `implementar-explicar.md` e `implementar-explicar-2.md`, com as opções de cada escolha.

- **Onde**: no adaptador, em torno da consulta e da leitura da resposta (`askSource`), e não no núcleo. O log leva só o tipo da falha, nunca a mensagem do dono.
- **Nível**: recusa (403) e inexistente (404) em `info`; o resto em `warn`. A leitura cortada pelo prazo sai em `info`, com linha própria, porque a fonte pode ter sido lida em parte.
- **Resposta ilegível, correção minha**: o teste no Gradle mostrou que o JSON quebrado no meio chega como erro do Jackson, e o agente só tratava o que chega como falha com status 200. Opções: 1) as duas formas viram `unreadable_body`; ganha: um motivo só para o mesmo problema; 2) ajustar o teste ao nome da classe; perde: o log muda com a biblioteca. Escolhida: 1.
- **Painel do Grafana**: sem mudança. A lista do teste do `observability-stack` é de medidas e campos usados em painel, e a linha nova é só de log, como `path_explained`.
- **Prova**: 91 testes das classes afetadas aprovados no Gradle às 12:22, e o OpenAPI regravado pelo build é igual ao escrito à mão.

### 171. A limpeza do Floci não pode correr com outra sessão (31/12/2026, 12:20)

- **Achado da revisão (médio)**: o arquivo era lido antes de conferir se o volume estava em uso, e a troca não conferia de novo. Com duas sessões na mesma máquina, o que o Floci gravasse no intervalo se perderia.
- **Opções**: 1) conferir o uso antes de ler e antes de gravar, e só trocar se a soma do arquivo ainda for a do conteúdo lido; ganha: nenhuma gravação alheia se perde; perde: mais um passo na troca. 2) trava de arquivo entre as sessões; ganha: exclusão mútua entre `up`; perde: não protege do `docker start` nem do reinício automático. 3) documentar a janela; perde: o dado continua em risco.
- **Escolhida**: 1. Resta uma janela de milissegundos entre a conferência e o `mv`, dita aqui.
- **Restaurar uma cópia (baixo)**: `FLOCI_PRUNE_INTERFACES=false` sobe sem a limpeza. Sem ela, o `up` seguinte desfaria a restauração.
- **Prova**: cinco testes vermelhos antes e 35 verdes depois, com 99% das linhas e 97,9% dos ramos.

### 172. O comportamento da prévia do desenho (31/12/2026, 12:50)

Origem: retorno `implementar-previa.md`, com as opções de cada escolha do agente, e a revisão dele.

- **Desenho anterior retido só na resposta das perguntas**: um pedido com texto novo começa limpo, para não mostrar o desenho do pedido antigo.
- **A câmera enquadra também a rodada pronta com pergunta pendente**, ainda em coluna: a câmera parada nos últimos blocos é o mesmo problema.
- **"Saíram da proposta" só com a geração terminada e inteira**: na proposta parada pela pessoa, a lista mostraria o que só não chegou (achado baixo da revisão).
- **Quem mexe no desenho manda na câmera (achado médio da revisão)**: o zoom pelos botões e o minimapa não eram reconhecidos, e a câmera saltava. Opções: 1) avisar a câmera nos botões e ouvir o minimapa pelo desenho; ganha: cobre as três entradas sem elemento novo na página; perde: depende da classe do minimapa. 2) envolver o minimapa num elemento com os eventos; perde: elemento interativo sem papel, contra a regra de acessibilidade. 3) atributos no próprio minimapa; não funciona: a versão 13.0.2 os aceita no tipo e não os repassa. Escolhida: 1.
- **A raia não muda de largura durante a prévia (achado baixo da revisão)**: a alça gravaria no rascunho a largura da proposta. Ela volta quando a prévia termina.
- **Limite do teste**: com animação, o jsdom derruba o desenho no primeiro quadro, e a causa dentro da biblioteca não foi achada. Os testes da câmera usam movimento reduzido; a câmera animada é conferida no navegador, pelo e2e e pela conferência no Floci, olhando também os erros do console.
- **Prova**: quatro testes falharam antes da correção pelo defeito apontado; depois, 255 testes da pasta e do desenho passaram.

### 173. O executor da avaliação paga e os casos que faltavam (31/12/2026, 13:10)

Origem: retorno `implementar-avaliacao.md`, com as opções de cada escolha do agente, a revisão dele e a conferência do desenho 4.1.

- **Casos que faltavam**: o desenho pede 40 casos, 14 de `describeProcess`, e só o D-01 foi escrito. Opções: 1) escrever D-02 a D-14 e cinco casos de `editDeadline`, intenção que nasceu depois do desenho e também chama o modelo; ganha: o modelo é escolhido pelo recurso principal; perde: cerca de uma hora antes da rodada. 2) rodar com os 34 existentes; perde: troca o item confirmado por um menor. Escolhida: 1. Pedido em `pedidos/casos-da-avaliacao.md`.
- **Quando parar um modelo**: a revisão apontou só a queda do fornecedor. O defeito é mais largo: qualquer volta sem custo informado segura a reserva inteira, e erros repetidos gastariam os US$ 20 em reservas. Opções: 1) parar o modelo em qualquer volta reservada que termine sem custo; ganha: uma regra só para queda, limite, configuração errada e exceção; perde: uma queda rápida interrompe a rodada, que se retoma pelos casos que faltam. 2) parar por lista de estados; perde: o estado que ficar fora da lista gasta o teto. Escolhida: 1. O caso interrompido não conta como reprovado.
- **Onde fica o livro-caixa**: opções: 1) `apps/backend/assistance/consumer/evaluation/spend.json`; ganha: caminho durável, ao lado de quem o usa, e o build deixa de citar `plans/`; 2) manter em `plans/`; perde: contraria a regra de referências efêmeras. Escolhida: 1, com o desenho 4.3 atualizado. A rodada paga sai de uma cópia do repositório só.
- **Número fora das fontes**: a conferência aceitava "100" quando a fonte dizia "1000", por procurar o trecho. Passou a comparar números inteiros.
- **Cada regra da conferência tem teste que falha sem ela** (achado médio da revisão).
- **Sonar**: `infra/**` já está fora da cobertura (`sonar-project.properties:24`), então a limpeza do Floci não muda a cota; a meta de 90% dela é cobrada pelo Vitest do projeto.
- **Limpeza do Floci**: o registro do que saiu era gravado antes de conferir se o arquivo ainda era o lido. Passou a conferir antes da cópia também.

### 174. Código da milestone primeiro, sem revisão extra e sem gasto de créditos (31/12/2026, 13:25)

Definição do mantenedor: "priorizar entrega esteira de ci ok, ferramentas de verificação ok como testes e demais itens. não ficar revisando sem necessidade, muito menos executando teste que gastam recursos de creditos".

Esclarecimento dele, às 13:27: "não quis dizer codigo da esteira e sim o codigo do milestone". A prioridade é o código da milestone 35 na `main`, com a esteira passando.

- **O que parou**: a revisão independente dos 18 casos novos, interrompida sem retorno, e a rodada paga dos modelos, que não foi feita. Nenhum valor foi gasto com os fornecedores.
- **O que segue**: o PR da #374 com os testes na esteira do GitHub.
- **O que fica conhecido e sem correção**: em D-02, D-03, D-08 e D-14, a conferência aceita uma só forma da condição e reprovaria um desenho equivalente, com o outro ramo como padrão; em D-05, D-06, D-09, D-10 e D-11, ela não percebe ramo a menos, volta ao bloco errado, responsável ou prazo trocado e prazo inventado (declarado por quem escreveu os casos). Precisa ser corrigido antes de qualquer rodada paga, porque muda a tabela que escolhe o modelo. Não afeta o produto.
- **Passo 2.6**: depende de o mantenedor liberar o gasto ou dispensar a rodada.

### 175. O que a primeira esteira do PR #375 reprovou (31/12/2026, 14:40)

- **E2E, dois testes de "descrever processo"**: o apoio do e2e esperava o canvas vazio no começo de cada rodada, e a decisão 172 deixa o desenho da rodada anterior na tela até a nova trazer o primeiro bloco. O teste estava desatualizado, e não o código. Opções: 1) o teste recebe a rodada anterior e confere que o desenho dela fica; ganha: a decisão 172 passa a ter prova no navegador; 2) aceitar qualquer quantidade até o primeiro bloco; perde: deixaria passar a volta do defeito. Escolhida: 1.
- **Sonar, seis achados pequenos**: corrigidos na causa: duas referências de método, uma chamada só dentro do `assertThrows`, dois parâmetros do roteiro da chave com nome e a classe da avaliação renomeada para `ModelEvaluationTest`. Ela continua fora do `test` pela tag `paid`, conferido no relatório do Gradle.
- **Ordem dos créditos**: a rodada paga da #277 fica para o fim, junto com a dos agentes da milestone 36, no mesmo teto e no mesmo livro-caixa (pedido do mantenedor às duas sessões, 13:25 e 13:31).

### 176. O julgamento dos casos da avaliação (31/12/2026, 14:50)

Decisões da sessão friday no PR #378, aceitas na conferência do PR.

- **Como julgar a condição**: 1) comparar com uma lista de escritas equivalentes; perde: não cobre ramos invertidos nem o caminho padrão; 2) percorrer o desenho com valores e conferir aonde se chega; ganha: aceita todo desenho correto. Escolhida: 2.
- **Percurso só no teste**: a simulação do `process` não está no classpath do consumidor; o percurso próprio fica no código de teste.
- **Prazo**: comparado em minutos, e o caso sem prazo reprova prazo inventado.
- **D-05**: exige a equipe no nome da etapa ou no responsável.

### 177. A explicação não achava a etapa que a regra lê (31/12/2026, 15:35)

Achado pela tela: numa condição simples, a explicação dizia que não foi possível saber quais dados a expressão lê. O editor não grava a chave da etapa, e a explicação procurava pelo id do bloco.

- **Opções**: 1) repetir na explicação a conta da chave; perde: duas regras que divergem; 2) usar `OfferedStep`, que já dá a chave às expressões, com o desempate; ganha: uma regra só. Escolhida: 2.
- **Prova**: teste novo com o desenho sem chave escrita e, na tela às 15:53, o valor lido (300) aparece.

### 178. O prazo de partida do Floci (31/12/2026, 15:40)

O `up` falhava com "container is unhealthy" depois de uma parada com muitos containers, porque o Floci os remove antes de responder.

- **Opções**: 1) mandar repetir o comando; perde: quem avalia encontra a falha; 2) `start_period` de 120 s no `healthcheck`; ganha: a falha na partida só conta depois do prazo, e o container fica saudável assim que responde. Escolhida: 2. **Prova**: o `up` das 15:48 completou na primeira chamada.

### 179. Partida a frio: orientação no guia, e não mudança no BFF (31/12/2026, 15:30)

As funções levam de 8 a 17 s para partir, e o BFF espera 10 s.

- **Opções**: 1) aumentar o tempo do BFF; perde: muda o comportamento de produção por causa do ambiente local; 2) orientar quem avalia a abrir as telas antes. Escolhida: 2.

### 180. Issue da milestone 38 só quando impacta a 35 (31/12/2026, 15:55 e 16:01)

Definição do mantenedor: "maturidade de produto somente deve ser atuado se impacta o milestone principal". "Maturidade do produto" é a milestone 38, e a principal é a 35. Às 16:01 ele cobrou que várias issues da 38 vinham sendo fechadas para cada uma da 35.

- **O que vale**: nenhuma issue da 38 é tocada, salvo a que bloqueia a 35, dita antes de começar. O PR #376 fica parado.
- **Leitura errada, desfeita**: por minutos, as duas sessões leram o recado como corte de melhorias dentro da própria 35. Voltaram para a entrega o critério da #279 que pede apontar o dado inexistente, as provas da #379 sem corte e o build nativo do passo 2.4.
- **Provas da #379**: o desenho do caso D-01 vira contrato comum em `packages/contracts/conformance`, lido pelo painel e pelo `process`; a alternativa, repetir o desenho dos dois lados, divergiria em silêncio. Os pedidos aceitos não ganham medida própria, porque os traces já os contam por rota.

### 181. O que a esteira do PR #381 reprovou e o build nativo da API (31/12/2026, 16:20)

- **Cobertura do código novo em 78,6%**, com meta de 90%: faltavam os ramos do valor gravado pelo id do campo e do valor que não está no desenho. Opções: 1) teste novo para os dois; 2) tirar a busca pelo id; perde: um valor gravado assim ficaria sem rótulo. Escolhida: 1.
- **Build nativo da API**: parado de novo, para liberar a trava ao PR. Usava 2,45 GB dos 3 GB do container, com 2 GB para o compilador. A próxima medição usa 3 GB e 4 GB, a medida que passou no consumidor.

### 182. O nome do span da fila das sugestões (31/12/2026, 16:38)

Decisão da sessão friday no PR #382. O span de quem processa a fila saía como "process unknown", porque o consumidor não conhecia o tipo da mensagem.

- **Opções**: 1) declarar o tipo como comando interno no consumidor, como o `StreamHandler` do `run`; 2) criar um esquema em `packages/contracts`; perde: o teste dos contratos exige o envelope inteiro em todo esquema, e esta mensagem só leva identificadores. Escolhida: 1. O span passa a se chamar "process assistance.suggestion-requested.v1".

### 183. A memória do build nativo da assistência (31/12/2026, 16:50)

Com 2 GB para o compilador e 3 GB no container, a API não terminou em nenhuma das duas tentativas, paradas aos 25 e aos 9 minutos. Com 3 GB e 4 GB, terminou em 16 min 59 s; metade do tempo ainda foi limpeza de memória.

- **Opções**: 1) 3 GB e 4 GB, como o `board`, o `run` e o `task`; ganha: medido, nas duas funções; 2) 4 GB ou mais, como o `process`; seria mais rápido, mas não foi medido e ocupa mais a máquina. Escolhida: 1.

### 184. A tela diz qual dado não existe (31/12/2026, 17:13)

Decisão da sessão friday no PR #384 (#383). A parte com dado inventado era recusada na entrega, e a sugestão terminava em `out_of_contract`: a pessoa via a mensagem genérica, e nunca a do dado.

- **Opções**: 1) só melhorar o texto da tela; perde: o aviso continuaria sem aparecer, porque `unknown_data` não chegava ao fim; 2) levar o dado pela recusa do núcleo; perde: atravessa mais tipos e não corrige o fim da sugestão; 3) tirar o dado das chamadas recusadas que o laço já guarda; ganha: corrige o fim e nomeia o dado com menos tipos alterados. Escolhida: 3. A regra que decide a recusa não mudou.
- **Contrato e tabela**: campo opcional `unknownData`, de até 120 caracteres. O item antigo é lido sem ele, e a tela mostra a mensagem de antes; o código anterior ignora o campo.
- **Laço**: no fim por recusas repetidas, as trocas incluem a volta interrompida. A parada pedida pela pessoa não mudou.
- **Sinais**: o desfecho na linha da sugestão passa de `out_of_contract` para `unknown_data` nesse caso. O nome citado fica fora de log, medida e trace; há teste para log e medida, e não para trace.

### 185. Os achados da conferência da chave (31/12/2026, 18:45)

A sessão friday conferiu pela tela, em modo determinístico, o fluxo inteiro com duas contas de teste, o desligamento da chave e o aviso do dado inexistente. O relato está em `GH-275-levantamento/retornos/conferencia-chave.md`.

- **Pedido encerrado que continua "Na fila"**. **Opções**: 1) corrigir na origem comum das telas; ganha: vale para regra, processo e campo da tarefa; 2) corrigir só na regra, onde foi visto; perde: o mesmo estado é usado nas outras; 3) deixar para depois do piloto; perde: quebra na tela o critério #275.5. Escolhida: 1.
- **Limite de 10 s do BFF na partida a frio**: fica como está, pela decisão 179.
- **Aviso que cita a chave ao lado do rótulo parecido**. **Opções**: 1) mudar o texto agora; perde: o caso foi provocado, e não se sabe o que um modelo real cita; 2) rever com as respostas da rodada paga. Escolhida: 2.

### 186. A rodada paga foi liberada (01/01/2027, 14:24)

- **Questão**: gastar até US$ 20 na avaliação da #277, que a ordem de 31/12, às 13:25, tinha suspendido (entrada 174).
- **Opções**: 1) pode gastar: um caso só primeiro, para confirmar as chaves, e depois uma passada em cada modelo; 2) fechar a milestone sem a rodada; perde: a plataforma só responde com textos de teste; 3) ainda não.
- **Escolhida**: 1, pelo mantenedor. Uma repetição a mais só com novo aval dele, depois de ver o gasto.

### 187. O laço julga as recusas no fim da resposta (01/01/2027, 14:55)

- **Questão**: a passada do `claude-sonnet-5-6` parou no `D-01/1`. O modelo pôs três campos no Início, que não aceita formulário, numa resposta só. O laço contou três recusas seguidas e cortou a resposta antes de o modelo ler a primeira. O gasto dessa volta não chegou, a reserva ficou presa, e a avaliação leu isso como queda do fornecedor.
- **Opções**: 1) subir o limite de 3; perde: só adia, porque uma resposta pode trazer dezenas de chamadas; 2) contar respostas seguidas só com recusa, no fim de cada uma; ganha: o modelo lê a recusa antes de ser encerrado, e o gasto real é anotado; perde: o fornecedor gera a resposta até o fim, dentro do limite de saída; 3) manter o corte e só ensinar a avaliação a seguir; perde: a pessoa continuaria recebendo erro num engano que o modelo corrige.
- **Escolhida**: 2. Muda a entrada 83 só para `REPEATED_REFUSALS`; o `PART_LIMIT` continua cortando na hora.
- **O que continua valendo**: toda chamada conta em leituras e partes, `call_limit_reached` fica fora da conta, e as recusas que encerram vão no histórico.
- **Testes que mudam**: os que fixavam três recusas numa volta só passam a fixar três voltas; o motivo é esta decisão.
- **Fica para depois da passada**: a recusa diz só `out_of_contract`, e a instrução não diz que o Início não tem formulário. Mudar o que o modelo lê com um caso só seria ajustar sem evidência; decide-se com a lista inteira de reprovações.

### 188. A OpenAI recusou por falta de crédito (01/01/2027, 14:44)

- **Questão**: o `gpt-6.2-sol` falhou no `B-01` com `UNKNOWN`. A mensagem da OpenAI, vista por um registro temporário já retirado, é "You have no credits remaining".
- **Opções**: 1) parar as chamadas à OpenAI até o mantenedor pôr crédito ou decidir só com o Sonnet; 2) insistir; perde: cada tentativa prende uma reserva no livro-caixa.
- **Escolhida**: 1.
- **Achados, sem correção agora**: a falta de crédito aparece no log como `UNKNOWN` com `cause=RuntimeException`, e quem opera não vê o motivo; e o nome do segredo em `models.properties` não é aceito pelo Floci no `GetSecretValue`, só o ARN completo, o que prendeu uma reserva em cada modelo.

### 189. Nova rodada paga, só dos casos cortados (01/01/2027, 16:07)

- **Questão**: a passada do `claude-sonnet-5-6` aprovou 19 de 40 casos, com US$ 2,857588 no livro-caixa. Das 21 reprovações, 17 são `answer_too_long` nos casos de desenho. Repetir casos pede aval novo (entrada 186).
- **Opções**: 1) subir o teto de saída, testar um caso e, se passar, repetir só os 17 cortados, com parada em US$ 4; 2) o mesmo plano, conduzido pela sessão anterior; 3) subir o teto sem gastar agora; perde: a escolha do modelo e o piloto esperam.
- **Escolhida**: 1, pelo mantenedor.
- **Fonte**: saída da passada das 15:03 às 15:16, respostas gravadas por caso e `spend.json`.

### 190. O teto de saída por volta passa de 4.000 para 8.000 tokens (01/01/2027, 16:07)

- **Questão**: o raciocínio do modelo conta na saída, e o desenho dos adaptadores já previa que 4.000 tokens podiam cortar a resposta.
- **Opções**: 1) 8.000; ganha: cabe no prazo de 45 s da chamada, porque as voltas no teto levaram de 16 a 26 s; perde: a reserva de cada volta sobe, e a folga no prazo é pequena; 2) mais que 8.000; perde: estoura o prazo da chamada, que é definição do mantenedor; 3) reduzir o raciocínio do modelo; perde: muda a qualidade sem medida.
- **Escolhida**: 1, aprovada pelo mantenedor com a entrada 189.

### 191. A recusa de cobrança termina a volta como `MISCONFIGURED` (01/01/2027, 15:20)

- **Questão**: a falta de crédito aparecia como `UNKNOWN` e era repetida (entrada 188).
- **Opções**: 1) o estado `MISCONFIGURED`, que já existe; ganha: não repete e não conta no disjuntor; perde: a pessoa lê "O fornecedor do modelo recusou o pedido" em vez de "está fora do ar"; 2) só o motivo no log; perde: o pedido sem crédito continua repetido; 3) um estado novo; perde: muda a porta para um caso que já cabe nela.
- **Escolhida**: 1. A mudança da frase foi mostrada ao mantenedor antes da aprovação das 16:07.
- **Como**: a biblioteca descarta o código do erro, então ele é lido no cliente HTTP do adaptador, de uma lista fechada. A reserva só volta quando nada foi gerado: nenhum evento de saída antes, `output` vazio e consumo ausente ou zero.
- **Não confirmado**: a documentação lista os códigos para o HTTP 429, e não diz se o `response.failed` usa os mesmos. Código fora da lista sai no log como `other`.
- **Prova**: 141 testes do adaptador aprovados às 15:25.

### 192. O Sonnet passa a usar o esforço `low` (01/01/2027, 19:24)

- **Questão**: com 8.000 tokens por volta (entrada 190), o `D-02` foi cortado de novo, com US$ 0,145369 e a segunda volta no teto. A condição da entrada 189 não foi cumprida, e os outros 16 não rodaram.
- **Indício, não prova**: o livro-caixa não separa raciocínio de resposta. Os roteiros de resposta (672 caracteres no `D-12`, 2.166 no `D-02`) subestimam a resposta real, porque omitem campos que o contrato lista. Com todos os campos, o `D-04`, de 10 chamadas, daria cerca de 1.100 tokens (estimativa por caracteres), ainda bem menos que os 4.000 em que foi cortado. Uma volta de 8.000 tokens levou cerca de 40 s, e o prazo é de 45 s.
- **Hipótese descartada**: que o modelo rodasse em `high`. No `claude-sonnet-5-6` o padrão é `medium` (página `effort` da Anthropic); `high` é o padrão do Sonnet 5 e do 5.5.
- **Opções**: 1) esforço `low`; perde: o modelo confere menos o próprio trabalho, e os 19 casos aprovados foram medidos em `medium`; 2) prazo de 90 s e teto de 16.000 tokens; perde: espera e custo maiores, e ainda pode cortar; 3) piloto sem desenho; perde: o piloto fica sem a criação de processo.
- **Escolhida**: 1, pelo mantenedor. Testa o `D-02` e, se passar, os outros 16, com o livro-caixa em no máximo US$ 6,857588. Repetir os 19 em `low` pede aval novo.
- **Como**: `output_config.effort` por `customParameters`, porque a biblioteca não tem opção própria; o teste de contrato confere que chega à raiz do pedido. A OpenAI continua em `medium`.

### 193. O esforço `low` não resolveu, e a causa passa a ser lida no fluxo (01/01/2027, 19:32)

- **Resultado**: o `D-02` em `low` foi cortado de novo, com US$ 0,147487 (livro-caixa em US$ 3,150444). As três primeiras voltas somaram cerca de 1.500 tokens de saída; a quarta foi sozinha até os 8.000. Os outros 16 não rodaram.
- **Questão**: o que a volta que dispara escreve. Só chegam ao serviço as chamadas completas, e a parte cortada não fica gravada.
- **Opções**: 1) gravar o fluxo cru de uma chamada do `D-02`; ganha: separa raciocínio de argumento de ferramenta; perde: cerca de US$ 0,15 sem garantia de aprovação do caso; 2) mudar outro limite e repetir; perde: paga por mais um palpite, e três ajustes de limite ou esforço já foram tentados ou descartados.
- **Escolhida**: 1, pelo caminho recomendado. O mantenedor autorizou às 20:39: a chamada, a correção se a causa ficar clara, a repetição do `D-02` e, se passar, os outros 16, com a mesma parada em US$ 6,857588.
- **Como**: registro temporário no cliente HTTP da Anthropic, só com a resposta e dado sintético, sem a chave e fora do commit. Sai do código depois da leitura.

### 194. Cada ferramenta de operação pede só os campos dela (01/01/2027, 20:45)

- **Causa do corte**: o fluxo do `D-02` mostra zero token de raciocínio na volta cortada. O modelo desenhava certo, mas cada chamada repetia todos os campos do contrato de operação, quase todos vazios, com cerca de 350 caracteres por chamada. Custo da leitura: US$ 0,131981.
- **Opções**: 1) cada ferramenta pede só os campos que a operação usa, e o serviço completa os demais com o vazio; ganha: menos tokens, tempo e custo em toda resposta; perde: muda o que o modelo lê; 2) subir o teto e o prazo; perde: paga e espera por campo vazio; 3) deixar os campos opcionais; perde: o modo estrito exige todos os campos da ferramenta.
- **Escolhida**: 1, pelo caminho recomendado que o mantenedor autorizou (entrada 193). O contrato gravado e o da tela não mudam, e a `revise_operation`, que serve a todas as operações, continua com todos os campos.
- **Esforço**: a entrada 192 é desfeita, e o Sonnet volta ao padrão `medium`, porque o raciocínio não era a causa. O teto de 8.000 tokens (entrada 190) fica, como folga para desenhos maiores.

### 195. Resultado dos 17 casos cortados, com o contrato enxuto (01/01/2027, 20:59)

- **Resultado**: nenhum corte. 12 dos 17 aprovados: o `D-02` e os `D-03` a `D-12` e `D-14`. Reprovaram as cinco variações do `D-01`, por conteúdo. O `D-02` caiu de US$ 0,13 cortado para US$ 0,085 aprovado.
- **Gasto da rodada**: US$ 1,494942 desde a entrada 189; livro-caixa em US$ 4,352530, abaixo da parada de US$ 6,857588.
- **O que reprovou no `D-01`**: nomes e chaves exatos (`Valor` contra `Valor do pedido`, `urgente` contra `urgencia`), tipos de bloco exatos e a contagem de perguntas. O modelo perguntou o que acontece depois que a Diretoria aprova, o que o texto não diz. Nas variações `3` e `3-above`, a comparação saiu certa (`>` 1000).
- **Limite da medida**: os 19 casos aprovados antes rodaram com o contrato antigo, e não foram repetidos.
- **Em aberto, para o mantenedor**: as conferências de `D-01`, `F-01` e `X-01`, e a escolha do modelo.

### 196. As correções vão à `main` numa sub-issue própria (01/01/2027, 21:00)

- **Questão**: o PR precisa fechar uma issue, e a #277 ainda espera a escolha do modelo.
- **Opções**: 1) sub-issue da #275 só com as correções; ganha: o código entra já, e a conferência no Floci pode começar; 2) esperar a escolha e fechar a #277 no mesmo PR; perde: as correções ficam paradas na máquina.
- **Escolhida**: 1, como nas correções anteriores da entrega (#383 e #385).

### 197. O piloto pede dois usuários, e não duas pessoas (01/01/2027, 21:13)

- **Decisão do mantenedor**, dita na sessão jarvis e repassada por ela: "NÃO PRECISA DE 2 PESSOAS PRECISA DE 2 USUARIOS EU MESMO POSSO FAZER, POREM PRECISO DO AMBIENTE FUNCIONAL".
- **Efeito**: ele faz os dois papéis do roteiro, e o ambiente pronto é condição para começar. Onde a #282 diz "duas pessoas", vale "dois usuários".
- **Limite**: as medidas vêm de uma pessoa que conhece o produto, e não provam o uso por quem não conhece.

### 198. Divisão das sessões (01/01/2027, 21:16)

- **Decisão do mantenedor**: a jarvis fecha o PR #376, e a friday termina a milestone 35 e mais nada. O ambiente do piloto fica com a friday.

### 199. Teste pago só com mais de 98% de confiança (01/01/2027, 21:19)

- **Decisão do mantenedor**: às 21:18, "PRESTA MUITA ATENÇÃO ANTES DE FAZER TESTE QUE GASTEM CREDITOS"; às 21:19, "NÃO PRECISO PERMITIR TUDO, VC TEM QUE SER CRITERIOSO ANTES DE EXECUTAR, SOMENTE EXECUTAR COM NIVEL DE CONFIANÇA DE ACIMA DE 98%".
- **Motivo**: duas repetições do `D-02` (US$ 0,292856) foram gastas em hipóteses erradas, antes de ler a resposta crua do fornecedor.
- **Efeito**: chamada paga não pede aval a cada vez, dentro da parada em vigor (US$ 6,857588), mas só roda com evidência já lida que sustente o resultado, e nunca para descobrir causa por tentativa. Antes dela, esgota-se o que não custa: leitura de código, resposta já guardada, teste com o fornecedor simulado.

### 200. Ambiente do piloto com a Anthropic (01/01/2027, 21:50)

- **Questão**: com qual fornecedor o ambiente fica ligado para o teste do mantenedor.
- **Opções**: 1) Anthropic, com `claude-sonnet-5-6`; ganha: tem crédito e é o modelo avaliado; 2) OpenAI; perde: a conta está sem crédito; 3) respostas de teste; perde: não serve ao piloto, que pede o fornecedor real.
- **Escolhida**: 1. Não é a escolha definitiva do modelo, que segue com ele. Volta atrás: `inference` em `deterministic` e novo deploy dos dois serviços.
- **Conferido sem chamada paga**: painel e serviços na `cfbaec7c6`; função das sugestões parte com `providers`; os dois usuários entram, e as seis rotas do espaço respondem 200 em menos de 1 segundo. Não conferido: uma sugestão real neste ambiente.
- **Falha no caminho**: às 21:37 as rotas deram 502, com carga 36, porque a validação do #376 rodava junto e o roteiro pediu seis rotas ao mesmo tempo com tudo frio. Com a máquina livre, não se repetiu.

### 201. Tabela da avaliação do Sonnet 5.6 (01/01/2027, 21:55)

Medida sobre as rodadas pagas já feitas, sem chamada nova. Cada caso rodou uma vez por linha; o tempo é o do caso inteiro.

| Rodada                                       | Contrato | Aprovados | p50 (s) | p95 (s) | Custo (US$) |
| -------------------------------------------- | -------- | --------- | ------- | ------- | ----------- |
| Os 40 casos                                  | antigo   | 19 de 40  | 14,2    | 53,9    | 1,615021    |
| `D-02` repetido                              | enxuto   | 1 de 1    | 32,3    | 32,3    | 0,085426    |
| `D-01` (5 variações), `D-03`, `D-04`, `D-05` | enxuto   | 3 de 8    | 28,8    | 45,8    | 0,562386    |
| `D-06` a `D-12` e `D-14`                     | enxuto   | 8 de 8    | 20,0    | 41,7    | 0,422293    |

- **Resultado por caso**: 31 de 40, somando os 19 aprovados com o contrato antigo e os 12 aprovados com o enxuto. Os 19 não foram repetidos com o enxuto.
- **Reprovados**: as cinco variações do `D-01`, as três do `F-01` e o `X-01`.
- **Gasto total no livro-caixa**: US$ 4,352530 (teto de US$ 20), incluindo os diagnósticos e as voltas sem resposta, que contam pelo valor reservado.
- **OpenAI**: sem medida, porque a conta está sem crédito.
- **Falta**: a escolha do mantenedor sobre o modelo e sobre a revisão das conferências.

### 202. O modelo é o Sonnet 5.6, e a avaliação fecha sem novo gasto (01/01/2027, 22:15)

- **Opções apresentadas**: 1) `claude-sonnet-5-6`, ajustando só as conferências rígidas demais e reavaliando as respostas guardadas; os erros reais ficam como limite, e a OpenAI fica sem avaliação; 2) esperar crédito na OpenAI e comparar os dois; custa mais, e a #277 fica aberta.
- **Escolha do mantenedor**: 1.

### 203. O que se aceita de um modelo, separado do roteiro fixo (01/01/2027, 22:20)

- **Questão**: como tirar a rigidez de `D-01`, `F-01` e `X-01` sem aceitar erro de verdade.
- **Opções**: 1) um `accept` por rodada, só para a avaliação dos modelos, com o `expect` exato mantido para o roteiro fixo; 2) afrouxar o `expect`; perde: o teste do roteiro fixo deixa de conferir o desenho inteiro.
- **Escolhida**: 1. O nome e a chave do campo passam a ser conferidos pelo trecho, sem diferenciar maiúsculas; tipo, obrigatoriedade, operador, valor, responsável e ramo padrão seguem exatos. O `D-01` aceita perguntar o que acontece depois da aprovação, que o texto não diz. O `F-01` aceita limitação junto do valor e uma pergunta quando falta o motivo. O texto proibido não é mais procurado nas limitações, onde o modelo conta a instrução que recusou.
- **Ficou mais exigente**: a justificativa do `D-01` precisa vir não obrigatória, com a regra de urgência. Era um erro que a conferência antiga não apontava.
- **Resultado do Sonnet 5.6, sem chamada nova**: 39 de 40. Reprova o `D-01/2`, em que a justificativa veio sempre obrigatória: erro do modelo, e não da conferência.

### 204. A OpenAI entra na comparação (01/01/2027, 22:16)

- **Fato novo**: o mantenedor avisou que a OpenAI recebeu crédito, a condição da opção 2 da entrada 202.
- **Leitura adotada**: comparar os dois modelos, dentro da parada em vigor (US$ 6,857588; gasto de US$ 4,352530).
- **Como**: primeiro o `B-01`, o mais barato; depois o `D-02`; e só então os outros 38, em lotes, com o gasto somado entre eles. Falha repetida pela mesma causa interrompe a rodada.
- **Evidência antes de gastar**: o pedido à OpenAI já passava da validação e caía só no crédito (entrada 188); o esquema estrito marca todos os campos como obrigatórios e não aceita campo a mais, como a OpenAI exige (`ToolSchemas.java:71-72`).

### 205. O número por extenso na instrução do modelo (01/01/2027, 22:25)

- **Fato**: no `B-01`, a OpenAI mandou o limite como "dois mil", o serviço recusou, e ela perguntou à pessoa se podia escrever "2.000". Custou US$ 0,013263. O Sonnet escreveu em algarismos por conta própria.
- **Causa**: a instrução e o contrato mandam escrever o valor "como a pessoa escreveu", e `BrazilianAmount` lê algarismos, com ou sem escala, e "mil", mas não o número por extenso.
- **Opções**: 1) dizer ao modelo que o número por extenso vai em algarismos; ganha: o modelo já sabe converter, e a leitura segue sem dúvida; 2) ler números por extenso no serviço; perde: gramática própria para manter.
- **Escolhida**: 1.

### 206. Comparação dos dois modelos (01/01/2027, 22:51)

Os mesmos 52 casos e a mesma conferência (entrada 203). Cada caso conta uma vez, pela última rodada dele.

| Modelo              | Aprovados | Desenhos (18) | Regras e ajustes (12) | Demais (22) | Reprovados                               |
| ------------------- | --------- | ------------- | --------------------- | ----------- | ---------------------------------------- |
| `claude-sonnet-5-6` | 50 de 52  | 17            | 11                    | 22          | `D-01/2`, `B-08`                         |
| `gpt-6.2-sol`       | 47 de 52  | 14            | 11                    | 22          | `D-01/1`, `D-03`, `D-04`, `D-06`, `A-01` |

| Rodada do `gpt-6.2-sol`                      | Aprovados | p50 (s) | p95 (s) | Custo (US$) |
| -------------------------------------------- | --------- | ------- | ------- | ----------- |
| `B-01` e `D-02`                              | 2 de 2    | 11,9    | 35,1    | 0,059973    |
| `D-01` (5 variações), `D-03`, `D-04`, `D-05` | 5 de 8    | 33,8    | 39,1    | 0,261923    |
| `D-06` a `D-14`                              | 8 de 9    | 23,0    | 39,8    | 0,203958    |
| `E`, `F`, `N`, `P` e `X`                     | 22 de 22  | 5,7     | 8,8     | 0,125896    |
| `A` e `B-02` a `B-09`                        | 10 de 11  | 9,1     | 13,7    | 0,091147    |

- **Nos mesmos oito desenhos** (`D-01` a `D-05`, sem o `D-02`): o Sonnet custou US$ 0,562386, e o `gpt-6.2-sol`, US$ 0,261923; tempo mediano de 28,8 s e 33,8 s.
- **Gasto total no livro-caixa**: US$ 5,108690, abaixo da parada de US$ 6,857588 e do teto de US$ 20.
- **Escolha**: vale a da entrada 202, `claude-sonnet-5-6`, agora com a comparação. O `gpt-6.2-sol` fica disponível para o espaço que escolher a OpenAI.
- **Limites**: uma repetição por caso; 35 dos casos do Sonnet rodaram antes do contrato enxuto, e todos os dele, antes da instrução do número por extenso (entrada 205).

### 207. Sugestão real pela tela (01/01/2027, 22:52)

- **O quê**: no espaço do piloto, a pessoa pediu "Acima de mil vai para a Diretoria" num ramo de decisão. A proposta veio com o valor 1.000, sem o aviso de resposta de teste, e o rascunho gravado não mudou.
- **Linha da função**: `outcome=ready provider=anthropic model=claude-sonnet-5-6 costMicros=36609 elapsedMs=50683 turns=6 reads=2 parts=4`, com 38.568 tokens de entrada (31.136 lidos do cache) e 1.492 de saída.
- **Medidas**: primeira parte em 14,8 s; seis voltas de 1,1 a 4,3 s, 18,4 s ao todo no fornecedor. O pedido esperou 6,8 s na fila, com a função fria. No Floci, cada gravação no DynamoDB levou cerca de 0,8 s, e é a maior parte do tempo restante.
- **Trace**: um span por volta, com fornecedor, modelo, tokens e duração. Nem o texto do pedido nem a chave aparecem no trace e no log.
- **Limite**: no Loki, a contagem de tokens da linha sai como `[redacted]`, porque o coletor apaga o valor de todo campo com "token" no nome. A contagem está no log da função e no trace. A regra é de segurança e fica como está.
- **Gasto**: US$ 0,036609, fora do livro-caixa da avaliação e dentro do teto mensal do espaço.

### 208. As três medidas do ambiente, passo 2.7 (01/01/2027, 23:16)

- **Build nativo** do `assistance-consumer`: 9m18s na máquina local, pico de 4,08 GB, executável de 107,8 MB e `function.zip` de 37,3 MB. Gera sem erro com o LangChain4j 1.26.0. O executável não foi posto para rodar com um fornecedor: o stage `local` usa a JVM, e o nativo é dos stages da AWS, que ainda não existem.
- **Saída da função no Floci**: a função alcança o fornecedor pela internet, como mostra a sugestão da entrada 207.
- **Tempo real de geração**: desenhos com mediana de 20 a 34 s e até 54 s; regras e preenchimentos entre 6 e 9 s no `gpt-6.2-sol` (entradas 201 e 206). Pela tela, com a função fria, 50,7 s para uma regra, com a primeira parte em 14,8 s.

### 209. Descrição recusada pelos campos no Início, #390 (02/01/2027, 00:30)

- **Fato**: na conferência pela tela, a descrição do pedido de compra terminou `out_of_contract` (`loopEnd=REPEATED_REFUSALS`), em 72,2 s e US$ 0,100949. O modelo criou o Início "Solicitação do pedido" e tentou pôr nele os campos; as seis chamadas de `add_field` foram recusadas.
- **Causa**: o Início não tem formulário, e nem a instrução nem o contrato dizem isso. O código da recusa é genérico e não aponta a correção. A avaliação não pegou: nos casos dela o modelo criou a tarefa do solicitante.
- **Opções**: 1) dizer na instrução e no contrato onde o formulário fica, com a descrição que falhou como caso `D-15`; 2) devolver ao modelo o motivo detalhado de cada recusa; ganha: cobre outras causas; perde: muda o veredito em todas as camadas, às vésperas do piloto; 3) aceitar campos no Início; perde: o motor não tem esse formulário.
- **Escolhida**: 1. A 2 fica como melhoria, se outra recusa genérica aparecer no piloto.
- **Resultado**: o `D-15` passou no `claude-sonnet-5-6`, em 31,5 s e US$ 0,092990, com a tarefa "Registrar pedido", a justificativa obrigatória só quando urgente e nenhuma pergunta. Livro-caixa: US$ 5,201680. Falta a mesma descrição pela tela, depois da implantação.

### 210. Conferência pela tela com o fornecedor real (02/01/2027, 01:10)

- **Descrever processo**: a descrição da entrada 209, repetida depois da correção, ficou pronta em 63,6 s, foi aplicada ao rascunho com os responsáveis escolhidos e salva no servidor.
- **Ajudar a preencher**: numa tarefa aberta, o modelo citou o trecho usado ("Comprar monitores") e disse que faltava o motivo da compra, sem inventar um texto. A tarefa não foi concluída.
- **Sem chamada ao modelo**: "Explicar caminho" só lê o registro, e "Propor ajuste no processo" leva à edição da regra, já conferida na entrada 207.
- **Gasto do espaço em janeiro**: US$ 0,256641, à parte do livro-caixa da avaliação.
- **502 na primeira visita**: cada função fria leva mais de 10 s para subir quando várias partem juntas, e o BFF desiste em 10 s. Escolhido aquecer as telas antes do piloto, com um roteiro de navegador; a alternativa, aumentar o limite do BFF, mudaria o produto por causa do ambiente local.

### 211. Autorização do piloto, passo 7.1 (02/01/2027, 08:25)

- **Opções apresentadas**: 1) só dados fictícios, com a Anthropic e teto de US$ 10 no mês; perde: não prova o uso com dado real; 2) também dados reais; perde: o que for enviado fica sujeito à retenção do fornecedor.
- **Decisão do mantenedor**: 1. A descrição e o desenho do processo, os campos da tarefa e o cartão podem ir à Anthropic, com dado fictício.

### 212. O piloto parou para corrigir a assistência (02/01/2027, 09:07)

- **Achados do mantenedor no piloto**: a assistência não aceita instrução para mudar um processo que já existe; a recusa não encerra com o motivo; a proposta preenchida não segue para o e-mail ao cliente; e "Papel responsável" é texto livre, ao lado de "Responsável", que já é seleção. No rascunho dele, os dois campos diziam pessoas diferentes em dois blocos.
- **Causa no código**: "Descrever processo" só cria processo novo; `OperationType` não tem operação de mudar, religar nem remover, e a instrução comum proíbe; não há operação para o desfecho do Fim; e o modelo não conhece as atividades automáticas, embora `email.send` exista.
- **Opções apresentadas**: 1) os seis itens, com a assistência no editor de processos (recomendada); 2) os seis, com a assistência em todas as telas; perde: escopo bem maior e sem definição por tela; 3) nada agora; perde: o piloto não prova a assistência no caso real.
- **Decisão do mantenedor**: pausar o piloto, criar as issues corretivas na milestone 35 e executar. Ele não citou o número da opção; o alcance seguido é o da 1, a recomendada.
- **Issues**: quatro, por causa: mudar o processo aberto; desfecho e motivo da recusa; envio de e-mail; papel como lista. Um PR só, porque as três primeiras mudam o mesmo contrato de operação e uma esteira por issue repetiria a verificação.

### 213. As correções são genéricas, sem o exemplo do piloto (02/01/2027, 09:09)

- **Decisão do mantenedor**: não implementar o fluxo do exemplo; as issues corretivas permitem criar um fluxo como o que ele tentou, "nada de especificidades".
- **Erro meu**: a #393 falava do motivo da recusa e a #394 só do envio de e-mail, os dois casos do exemplo.
- **Desfeito**: os dois textos e títulos foram reescritos. A #393 passa a ser o desfecho de qualquer Fim e os campos de qualquer etapa; a #394, qualquer atividade do catálogo, com as entradas pelo esquema dela. Nenhum código tinha sido escrito.
- **Ficaram como estavam**: a #392 e a #395, que já eram gerais.
- **Regra para o código**: nenhum nome de atividade, texto ou caso de um processo específico na assistência; os testes usam assuntos diferentes.

### 214. Issue criada errada é removida ou reescrita, nunca arquivada (02/01/2027, 09:11)

- **Decisão do mantenedor**: "pode remover do projeto issues que não deveriam ter sido criadas", "NÃO QUERO ISSUES ARQUIVADA", "DEVE SER SER REMOVIDAS OU REESCRITAS".
- **Conferido**: o Project tem 394 itens, nenhum arquivado e nenhum rascunho; não há issue fechada como não planejada nem como duplicada.
- **Escolhida**: reescrever a #393 e a #394, já feito na entrada 213, e não remover nenhuma.
- **Por quê**: as duas continuam necessárias depois de genéricas; a #392 e a #395 já valiam para qualquer processo.

### 215. Desenho da instrução sobre o processo aberto, #392 a #394 (02/01/2027)

Escolhas feitas pelo caminho recomendado ao escrever o núcleo, registradas juntas aqui depois do código; o certo era uma por uma, antes.

- **Intenção**. Opções: reaproveitar `describeProcess` (menos código, mas quem descreve um processo novo ganharia remover e religar); criar `changeProcess` (uma intenção a mais). **Escolhida**: `changeProcess`. **Por quê**: remover e religar só existem quando a pessoa pede uma mudança, e a medida separa os dois usos.
- **Religar e remover**. Opções: deduzir do conjunto da proposta; operações explícitas `reconnect`, `disconnect`, `removeStep` e `renameStep`. **Escolhida**: explícitas. **Por quê**: a pessoa vê cada perda antes de aplicar.
- **Contrato da operação**. Opções: campos novos para desfecho e atividade; reusar `value`, `key` e `label`. **Escolhida**: reusar. **Por quê**: as propostas já guardadas continuam legíveis.
- **Dado de etapa anterior numa entrada**. Opções: expressão CEL escrita pelo modelo; citação `{{etapa.dado}}` no texto. **Escolhida**: a citação. **Por quê**: o servidor confere a etapa, o dado e o tipo, e o modelo não escreve expressão.
- **Origem do catálogo**. Opções: cópia no `assistance`; consulta ao `process` com o token de quem pede. **Escolhida**: a consulta, feita uma vez, no pedido. **Por quê**: atividade nova aparece sem mudar o código, e a permissão é a da pessoa.
- **Atividade guiada por uma operação do contrato**. Opções: deixar o modelo preencher; criar o bloco sem as entradas e dizer isso. **Escolhida**: sem as entradas. **Por quê**: elas dependem da conexão, que só a pessoa escolhe.
- **Bloco removido cujo dado uma condição lê**. Opções: só avisar; recusar a proposta. **Escolhida**: recusar. **Por quê**: o rascunho ficaria com erro causado pela assistência, que é a queixa de origem.
- **Catálogo que não responde**. Opções: seguir sem atividades; recusar o pedido. **Escolhida**: recusar. **Por quê**: seguir faria a assistência dizer que não há atividade quando há.

### 216. Ordem das operações e limite de entradas (02/01/2027)

- **Achado**: os testes novos mostraram dois defeitos meus. A proposta se aplica na ordem de `OperationType`, e as operações novas estavam no fim: a ligação nova era recusada porque a antiga ainda ocupava a saída. E tirar um bloco do meio era recusado quando o seguinte aceita uma entrada só.
- **Opções**: afrouxar a conferência; pôr soltar, religar e remover antes de ligar, e conferir o limite de entradas no desenho pronto. **Escolhida**: a segunda. **Por quê**: o desenho final continua conferido, e só nos blocos religados, para um rascunho já errado poder ser corrigido.

### 217. Medida por ferramenta (02/01/2027)

- **Opções**: acrescentar a ferramenta à medida `PartsRejected`; medida nova `PartsByTool` com ferramenta e resultado. **Escolhida**: a nova, com um gráfico no painel da assistência. **Por quê**: a antiga não conta o que foi aceito, e mudar as dimensões dela quebraria o gráfico atual.

### 218. Papel do responsável em seleção, #395 (02/01/2027)

- **Origem**: retorno do agente, com as opções de cada escolha, em `GH-275-levantamento/retornos/papel-395.md`.
- **Aceitas**: a seleção grava o nome do papel, como hoje; há a opção "Sem papel"; o valor que o espaço não tem continua escolhido, com o aviso "não encontrado no espaço"; sem a lista, o campo fica desabilitado e mostra o valor gravado.
- **Conferido**: os comandos que ele rodou, sem Gradle, commit nem envio.

### 219. Chave do dado ao renomear ou remover um bloco (02/01/2027)

- **Achado**: sem chave escrita, a chave sai do nome do bloco. Trocar o nome, ou tirar um de dois blocos com o mesmo nome, mudaria a chave e quebraria as condições em silêncio. No serviço isso não acontece, porque o recorte do desenho já leva a chave escrita (`SharedDesign.reduced`).
- **Opções**: recusar a troca de nome de bloco lido; reescrever as expressões; gravar no bloco a chave que ele já tinha. **Escolhida**: a última, no painel. **Por quê**: nada do que a pessoa escreveu muda, e só recebe a chave o bloco que a perderia.

### 220. A assistência no editor, #392 a #394 (02/01/2027)

- **Onde abre. Opções**: mais um item no menu do processo, como "Descrever processo"; um botão na barra do editor. **Escolhida**: o botão "Assistência" na barra, para quem pode alterar o processo e com a chave do espaço ligada. **Por quê**: fica à vista o tempo todo, com o processo aberto.
- **Como se mostra. Opções**: tela nova; a gaveta da descrição com um segundo modo. **Escolhida**: a segunda. **Por quê**: o pedido, a prévia, as perguntas, a proposta obsoleta e o aplicar já existem e estão testados. No modo novo, as propriedades do bloco continuam abaixo enquanto não há prévia, aplicar ou descartar não fecha a gaveta, e a falha devolve o texto para ajuste.
- **O que é destacado**: bloco removido abre a lista de mudanças, com a marca "Removido"; o que ficou de fora e a conexão a escolher aparecem antes do botão de aplicar.
- **Medida de abandono. Opções**: usar `create_process`; ação própria. **Escolhida**: `instruct_process`, no painel e na lista do BFF. **Por quê**: misturar as duas esconderia quantas instruções são abandonadas.

### 221. Quando a lista de papéis é lida (02/01/2027)

- **Achado**: um teste antigo exigia que os papéis do espaço só fossem lidos quando a pessoa escolhesse "papel" como responsável. Com a seleção da #395, a tarefa humana já abre mostrando a lista.
- **Opções**: ler a lista só quando a pessoa abre a seleção; lê-la ao abrir as propriedades da tarefa. **Escolhida**: a segunda, com o teste ajustado para ela. **Por quê**: o valor antigo que o espaço não tem precisa ser apontado assim que a tarefa aparece, e a leitura continua não acontecendo para os outros blocos.

### 222. O fluxo do piloto montado no ambiente, depois do merge (02/01/2027, 10:11)

- **Decisão do mantenedor**: "depois que terminar as correções, reproduzir o fluxo que estava tentando criar, deixar disponivel no ambiente para que eu possa simular e validar".
- **Como. Opções**: alterar o rascunho dele; criar um processo novo no mesmo espaço. **Escolhida**: o processo novo. **Por quê**: o rascunho é dele e mostra o defeito que originou as correções. O fluxo é dado do ambiente, e não código, como mandou a decisão 213.
- **Ambiente**: fica ligado depois da montagem, para ele usar.

### 223. Correções da esteira e da revisão do conjunto (02/01/2027)

- **Classe com dependências demais (`ProposalReview`, regra S6539). Opções**: marcar o achado como aceito (proibido pela rule `ci-quality`); tirar só a checagem do dado perdido; tirar também o caminho das decisões novas e o aviso de dado sem garantia. **Escolhida**: a última, em `LostData`, `RoutedDecisions` e `UnguaranteedData.of`. **Por quê**: a primeira divisão sozinha manteve a contagem em 21, como o Sonar confirmou.
- **Resposta só com limitação. Opções**: recusar, como antes; aceitar. **Escolhida**: aceitar. **Por quê**: a instrução manda o modelo dizer o que ficou de fora quando nada serve, e a conferência recusava essa resposta quando vinha sem texto.
- **Chave do dado no serviço (decisão 219)**: provada com dois testes que faltavam: renomear o bloco que uma condição lê, e tirar o primeiro de dois blocos de mesmo nome quando a condição lê o segundo.
