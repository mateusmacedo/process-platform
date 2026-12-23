# GH-117: relatório de decisões

Relatório da issue [#117](https://github.com/mateusmacedo/process-platform/issues/117), "Provar o OpenTelemetry e a pilha Grafana no Floci", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-117-observabilidade-no-floci.md](./GH-117-observabilidade-no-floci.md). As decisões do tema, com a recomendação de cada uma, estão no plano. O relatório nasceu logo depois das issues, porque o nome dele leva o número; as entradas anteriores a 20:10 foram escritas a partir da conversa e das fontes citadas.

## Decididas pelo mantenedor

| Data e hora                | Questão                           | Escolha                                                                                                                                               |
| -------------------------- | --------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------- |
| 22/12/2026 19:00           | Padrão e forma do trabalho        | OpenTelemetry como padrão, ferramentas open source, investigação e plano antes do código, parada para aprovação antes de adotar                       |
| 22/12/2026 19:11           | Referências                       | Aproveitar as implementações de observabilidade dos projetos dele                                                                                     |
| 22/12/2026 19:16           | Divisão do trabalho               | Issues e milestones para progredir por partes, sem acumular tudo numa entrega                                                                         |
| 22/12/2026 19:45           | Pilha de preferência              | Grafana Labs, que ele já usa; a pergunta era se há impedimento grave ou algo a decidir                                                                |
| 22/12/2026, cerca de 20:06 | Milestone e duas primeiras issues | Criar a milestone `Observabilidade`, a #117 e a #118, com worktree, plano e relatório; sem código, dependência, commit ou push                        |
| 22/12/2026 20:13           | Como seguir                       | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto, sem interromper a entrega |

## Escolhidas pelo caminho recomendado

### Destino da telemetria: do Jaeger para a pilha Grafana (22/12/2026, 19:45 a 20:02)

- **Questão**: a primeira proposta usava o Jaeger v2 sem Collector, escrita antes de ler as referências e de conhecer a preferência do mantenedor.
- **Opções**: 1) manter o Jaeger: um processo só, Apache-2.0; perde: só traces e fora do modelo dos outros projetos; 2) a pilha Grafana em partes (Collector, Tempo e Grafana; depois Loki e Prometheus): ganha: o modelo que ele já opera, com navegação entre os sinais; perde: mais memória e licença AGPL a aceitar; 3) a pilha inteira de uma vez: perde: os limites de memória somam de 4 a 6 GB nas referências.
- **Escolhida**: 2, como alvo da prova; a adoção continua pendente. **Por quê**: não apareceu impedimento grave, e a preferência é do mantenedor. **Fonte**: leitura dos projetos `marketplace-nx` e `dmpf`, conferida em segunda leitura, e as licenças nos repositórios de cada ferramenta.

### Provar antes de adotar (22/12/2026, 20:02)

- **Questão**: nenhuma referência roda em Lambda nem no Floci.
- **Opções**: 1) prova em projeto descartável fora do repositório: ganha: nada a desfazer se falhar; perde: um passo antes do primeiro resultado visível; 2) começar pela pilha no Terraform do repositório: ganha: tempo; perde: contraria o ADR 0011 antes da decisão e pode ser jogado fora se a rede não funcionar.
- **Escolhida**: 1. **Por quê**: o nome do Cloud Map só resolve dentro da VPC (`infra/local/README.md:97`), e nenhum `serverless.yml` declara `vpc`. **Fonte**: precedente das provas 00.8e a 00.8g1 ([fundação](./00-fundacao.md)).

### Uma issue por parte, e só duas abertas agora (22/12/2026, 20:02)

- **Opções**: 1) abrir as nove: ganha: o tema inteiro visível; perde: promete o que a prova pode derrubar; 2) abrir a prova e a correlação e listar as outras no plano; 3) uma issue única com fases: perde: acumula, o que o mantenedor pediu para evitar.
- **Escolhida**: 2. **Por quê**: as outras sete dependem do resultado; a correlação não depende dele. **Fonte**: pedido do mantenedor de 19:16.

### Correlação: diagnóstico corrigido antes de abrir a #118 (22/12/2026, 20:07)

- **Questão**: a primeira leitura dizia que o log dos consumidores saía sem correlação, porque a amostra do stream do `board` tinha o `mdc` vazio em todas as linhas.
- **Opções**: 1) abrir a issue com essa leitura; 2) conferir as linhas por mensagem em cada Lambda antes.
- **Escolhida**: 2. **Por quê**: as linhas vazias eram o resumo do lote, que junta várias operações. Nas linhas por mensagem, o `board-consumer` leva o `operationId` nas 63 da amostra, e o `integration-consumer` em nenhuma das 347. A conferência mostrou também que as APIs Java não registram o pedido atendido. **Fonte**: `filter-log-events` nos grupos `/aws/lambda/*` do Floci e `StreamBatch.java`.
- **Correção de 22/12/2026, 20:31**: o diagnóstico que esta entrada adotou também estava errado num ponto. O id da invocação da Lambda não toma o lugar do cabeçalho: nas cinco APIs medidas o id enviado voltou no erro. A medição e o que mudou no escopo estão no relatório da #118, que nasce no PR dela.

### Tipo, áreas, prioridade e estimativa (22/12/2026, 20:08)

- **Questão**: os campos que a rule `github-tracking` exige.
- **Opções**: na #117, `Spike` ou `Feature`; na #118, `Bug` ou `Improvement`, com P1 ou P2.
- **Escolhida**: #117 `Spike`, `area:infra` e `area:docs`, P2, 5 pontos; #118 `Bug`, P1, 5 pontos, com as áreas dos seis serviços Java, do BFF, das libs compartilhadas e da documentação. **Por quê**: a #117 só entrega conhecimento. Na #118, o `forward_request_id.go` declara uma ligação que só existe em parte, e ela muda serviços que as entregas 13 a 16 também mudam, então vem antes. **Fonte**: `issue-create.mjs --dry-run` das duas e as estimativas de issues parecidas (#39 com 5, #63 com 8).

### `Status` das issues (22/12/2026, 20:08)

- **Opções**: 1) `In Progress`, porque o plano já está sendo escrito; 2) `Todo` até o aval do mantenedor.
- **Escolhida**: 2. **Por quê**: a prova e a correção não começaram; o `Start date` do Project é a primeira passagem para `In Progress`. **Fonte**: rule `github-tracking`.

### Onde fica o mapa do tema (22/12/2026, 20:10)

- **Opções**: 1) no plano da #117: um arquivo a menos; perde: o mapa mora no plano de uma issue; 2) num arquivo próprio do tema: perde: a rule `decision-report` só prevê plano por issue.
- **Escolhida**: 1. **Por quê**: segue a convenção, e a #117 é a que decide se as outras existem. O plano e o relatório da #118 nascem na worktree dela. **Fonte**: rule `decision-report`.

### Milestone própria com a entrega 12 em andamento (22/12/2026, 20:15)

- **Questão**: a rule `github-tracking` diz duas coisas. O trabalho transversal entra na milestone da entrega em andamento, que hoje é a 12; e tema novo ganha milestone própria, mas o texto prevê isso para quando não há entrega em andamento.
- **Opções**: 1) milestone `Observabilidade`: ganha: o tema tem nove partes e fecha sozinho; perde: contraria a leitura literal da primeira frase; 2) milestone 12: ganha: segue a letra; perde: a 12 é do construtor de formulários e fecharia com issues que não são dela.
- **Escolhida**: 1, já aprovada pelo mantenedor às 20:06. A rule passa a dizer que um tema com várias issues tem milestone própria mesmo com entrega em andamento. **Fonte**: `.agents/rules/github-tracking.md`, seção "Labels, milestones e PRs".

### As oito decisões do tema (22/12/2026, 20:15)

- **Questão**: pilha local já, licença AGPL, EMF, dependências, id de negócio em span, pai ou link, `traceparent` no envelope e caminho do log.
- **Opções**: as do plano, em "Decisões do tema", com o que cada uma ganha e perde.
- **Escolhida**: a recomendada em cada uma, pela orientação de 20:13. **Por quê**: o mantenedor delegou o caminho; a prova ainda pode mudar a da rede e a do log. **Fonte**: o plano e a mensagem de 20:13.

### Linha por pedido nas APIs Java (22/12/2026, 20:15)

- **Questão**: a #118 afirmava, por amostra pequena, que as APIs Java não registram o pedido atendido.
- **Opções**: 1) manter com a amostra; 2) conferir no código; 3) tirar da issue.
- **Escolhida**: 2. **Por quê**: confirmado: nenhum `application.properties` liga o `access-log`, e nos adaptadores REST só o `CommonErrorMapper` escreve log, e só em erro. A issue passa a citar o código. **Fonte**: `rg` em `apps/backend` e `packages/rest-errors`.

### Caminho de rede da Lambda até o Collector (22/12/2026, 21:32)

- **Questão**: por onde a Lambda, sem VPC, envia os spans.
- **Opções**: 1) nome no Cloud Map: ganha: acompanha a troca da tarefa, sem TLS nem listener, e já é o padrão do Temporal; perde: na AWS a Lambda precisaria de VPC para resolver o nome; 2) ALB com listener HTTP próprio: perde: recria o achado S5332 do Sonar; 3) listener 443 existente: perde: exige CA e nome de servidor no SDK; 4) endereço da tarefa: falhou.
- **Escolhida**: 1. **Por quê**: funcionou em 2 ms e continuou depois da troca da tarefa. O tema é só local, e a AWS real fica para o gatilho dela. **Fonte**: retorno da prova, seção "Rede".

### Dados da pilha local são descartáveis (22/12/2026, 21:32)

- **Questão**: o volume nomeado do ECS é ignorado pelo Floci.
- **Opções**: 1) volume da própria tarefa: ganha: simples; perde: traces e logs somem no reinício; 2) EFS: ganha: persiste; perde: mais um recurso, e a parada abrupta pode perder o bloco aberto.
- **Escolhida**: 1. **Por quê**: trace local serve para investigar o que acabou de acontecer. A premissa de que o log de origem continua no CloudWatch do Floci caiu às 23:09 (entrada "Limite de eventos de log do Floci"). **Fonte**: retorno da prova, seção "Configuração".

### Log pelo CloudWatch mantido, com a perda declarada (22/12/2026, 21:32)

- **Questão**: a decisão 8 dependia da prova, e o componente perde evento que chega atrasado.
- **Opções**: 1) manter: ganha: nenhum serviço muda, e as 30 linhas reais chegaram; perde: não serve para a AWS como está; 2) cada serviço enviar por OTLP: perde: muda o contrato de log e o log da `quarkus-opentelemetry` é prévia técnica.
- **Escolhida**: 1, só para o ambiente local; o CloudWatch segue como fonte dos logs. A AWS real pede nova decisão. **Por quê**: no Floci a hora do evento e a da gravação coincidem. **Fonte**: retorno da prova, seção "Log no Loki".

### Prova dividida em pilha e instrumentação (22/12/2026, 21:32)

- **Questão**: a prova da pilha terminou, e a de instrumentação pede código em Quarkus e em Go.
- **Opções**: 1) um agente novo; 2) o mesmo agente, com roteiro novo.
- **Escolhida**: 2. **Por quê**: ele já conhece o ambiente e tem os arquivos da pilha. **Fonte**: retorno da prova, seção "Não feito".

### Escolhas do agente da prova (22/12/2026, 21:32)

- **Criação dos recursos**: 1) Terraform próprio; 2) chamadas `aws`. Escolhida: 2, mais rápida para repetir; o Terraform fica para a parte 3.
- **Linguagem da Lambda de teste**: 1) Node; 2) Go. Escolhida: 2, porque não havia imagem de Node na máquina.
- **Configuração do Tempo**: 1) imagem derivada; 2) container que preenche o volume. Escolhida: 2, e a derivada só no Loki, para cobrir as duas técnicas.
- **Coleta de log**: 1) no mesmo Collector; 2) numa tarefa separada. Escolhida: 2, para não derrubar o de traces durante o teste.
- **Persistência**: 1) parar no volume nomeado; 2) testar o EFS. Escolhida: 2, a única via que restava.
- **Fonte**: retorno da prova, seção "Decisões".

### Limite de eventos de log do Floci (22/12/2026, 23:09)

- **Questão**: os grupos das APIs apareceram vazios poucos minutos depois da prova da #118, porque o log de depuração do Collector ocupou quase todo o espaço.
- **Opções**: 1) manter a coleta pelo CloudWatch e calar o Collector; 2) trocar a coleta por OTLP direto dos serviços; 3) guardar o Loki em EFS para o log durar mais.
- **Escolhida**: 1. **Por quê**: o atraso de 7 a 9 s da coleta é bem menor que o tempo de expulsão com o volume normal, e a opção 2 muda o contrato de log. A parte 3 nasce com o Collector em `info` e sem o exportador de depuração; o EFS volta a ser avaliado na parte dos logs. **Fonte**: contagem de eventos por grupo com `filter-log-events`.

### Modo de envio dos traces (23/12/2026, 00:35)

- **Questão**: nenhum modo pronto do Quarkus garante a entrega antes da resposta da Lambda.
- **Opções**: 1) lote: ganha: não atrasa o pedido, não sente o Collector fora do ar e entregou 200 de 200 no Floci; perde: na AWS, o congelamento pode reter ou perder spans; 2) descarga por invocação: ganha: 100 de 100 antes da resposta; perde: handler próprio em cada serviço Quarkus, 8 a 9 ms por pedido e até 2 s com o Collector fora; 3) `quarkus.otel.simple` e `WithSyncer`: perde: não garante a entrega em Quarkus e custa 10 s por pedido em Go quando o Collector cai.
- **Escolhida**: 1. **Por quê**: o tema cobre só o ambiente local, onde o lote basta, e telemetria não pode atrasar nem derrubar o pedido. A opção 2 fica registrada para a AWS real. **Fonte**: retorno da prova, seções 1 e 2.

### Onde limpar os atributos dos spans (23/12/2026, 00:35)

- **Questão**: query, caminho com ids e URL inteira saem crus das duas bibliotecas.
- **Opções**: 1) lista permitida no Collector: ganha: um ponto só, igual para Java e Go; perde: o dado sai do serviço até o Collector, na rede da plataforma; 2) filtro em cada serviço: ganha: o dado nem sai; perde: duas implementações para manter iguais; 3) as duas.
- **Escolhida**: 1. **Por quê**: a redação num ponto central, com lista permitida, é a regra de log do mantenedor, e o log do próprio serviço já não leva esses valores. **Fonte**: retorno da prova, seção 6, e a rule `error-handling`.

### Contexto vindo de fora (23/12/2026, 00:35)

- **Questão**: o `traceparent` recebido vira pai por padrão, e o plano pede o contrário na fronteira.
- **Opções**: 1) recusar em todo serviço: perde: quebra o trace entre o BFF e as APIs; 2) recusar só na borda (o BFF e a rota de entrada externa do `integration`): ganha: o trace interno segue inteiro.
- **Escolhida**: 2, com o `tracestate` descartado em todos. **Por quê**: só a borda recebe pedido de quem não é da plataforma. O `otelhttp` tem opção pronta para isso; no `integration`, a forma sai da parte 5. **Fonte**: retorno da prova, seções 1, 3 e 5.

### Pilha fora do ambiente padrão (23/12/2026, 00:35)

- **Questão**: a pilha ocupa cerca de 550 MB, e a fila de validação parou três vezes nesta sessão por falta de memória livre.
- **Opções**: 1) subir com o ambiente local; 2) env próprio, ligado quando se quer investigar.
- **Escolhida**: 2. **Por quê**: quem não investiga não paga a memória, e o serviço funciona igual sem o Collector. **Fonte**: medição de memória da prova e o mínimo de 3,5 GB do `heavy-run`.

### Escolhas do agente da instrumentação (23/12/2026, 00:35)

- **Protocolo no Quarkus**: 1) gRPC, o padrão; 2) `http/protobuf`. Escolhida: 2, o receptor já provado.
- **Segunda função**: 1) ALB; 2) Function URL. Escolhida: 2, sem recurso extra.
- **Contagem de chegada**: 1) busca no Tempo; 2) log de depuração; 3) métrica do Collector. Escolhidas: 2 e depois 3, porque o Tempo demora a indexar.
- **Descarga que falhou no filtro**: 1) registrar e parar; 2) tentar no handler. Escolhida: 2, porque era o centro da pergunta.
- **Filtro do `tracestate`**: 1) rota do Vert.x; 2) propagador próprio. Escolhida: 2, porque a extração acontece antes das rotas.
- **Grafana durante os builds**: 1) manter; 2) escalar a zero. Escolhida: 2, porque o build esperava memória.
- **Fonte**: retorno da prova, seção "Decisões que tomei".

### Seguir com o tema (23/12/2026, 00:55)

- **Questão**: a prova libera ou não as partes 3 a 9.
- **Opções**: 1) abrir as sete issues, com as dependências entre elas; 2) abrir só a 3 e as outras conforme o trabalho anda; 3) parar o tema.
- **Escolhida**: 1. **Por quê**: rede, configuração, memória e envio passaram, nenhum limite achado derruba uma parte, e o mantenedor mandou levar todas as issues do tema à `main`. As sete abertas deixam a ordem e o escopo à vista entre sessões. **Fonte**: "Resultado das provas" do plano; issues #121 a #127.
