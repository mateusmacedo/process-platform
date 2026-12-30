# GH-303: relatório de decisões

Plano: [GH-303-access-no-ecs.md](./GH-303-access-no-ecs.md).

## O que o mantenedor decidiu

### O `access` vira task do ECS (29/12/2026)

- **Questão**: o `access` responde a permissão de cada comando dos outros serviços, e na Lambda ele tem partida fria.
- **Escolhida**: passa para o ECS, depois da milestone "Painel em modo produção", com milestone e issues próprias.

### Escopo com os 9 elementos (29/12/2026)

- **Opções**: 1) os 9 elementos: imagem; serviço no ECS em ambiente Terraform próprio; entrada privada por API Gateway com VPC Link; endereço no SSM do Terraform; permissões próprias; duas instâncias com escala automática; observabilidade e alerta; troca sem queda, com a Lambda no ar até o ECS se provar; ADRs, guias e scripts; 2) os mesmos, sem a escala automática; 3) só imagem e ECS, sem trocar quem o chama.
- **Escolhida**: 1. O `access-consumer` continua na Lambda.
- **Fontes da lista**: `envs/local/services/services.auto.tfvars:59` (o ambiente `services` lê o endereço do `process`), `modules/alb/main.tf:17` (ALB público), `modules/service-ecs/variables.tf:127` (uma instância por padrão, sem escala automática) e `apps/backend/access/serverless.yml:63-88` (permissões de hoje).

### Entrada pelo balanceador interno (29/12/2026)

- **Questão**: o que fica entre o API Gateway (VPC Link) e os containers, porque o critério da entrega é não perder pedido na troca nem na parada de uma instância.
- **Opções**: 1) balanceador (ALB) interno: só a instância saudável recebe pedidos, e a parada espera os que estão em andamento; custa um recurso a mais na plataforma, com custo fixo na AWS real, e no Floci o trecho interno fica em HTTP; 2) Cloud Map direto: menos um recurso, sem espera na parada.
- **Escolhida**: 1.
- **Fonte**: [levantamento](./GH-303-levantamento.md), "A entrada privada".

### Sem medição nova, e a milestone se conclui (29/12/2026)

- **Pedido**: "chega de medições, concluir" a milestone 37.
- **O que sai**: a queda abrupta de uma instância medida de novo pela porta de um serviço (critério da #332), a escala com métrica publicada e qualquer nova rodada de carga.
- **O que fica sem prova**: quanto a repetição da consulta reduz a perda na queda abrupta. Antes dela, com duas instâncias, foram 129 de 916 pedidos.

### Merge dos dois PRs finais (29/12/2026)

- **Questão**: autorizar de uma vez o PR #363 e o da #311, cada um só com a esteira verde e o Sonar em A, sabendo que as #331 e #332 fecham sem a medição da queda abrupta e sem a validação do token no aquecimento.
- **Opções**: 1) os dois; 2) só o #363; 3) nenhum ainda.
- **Escolhida**: 1.

## O que foi escolhido pelo caminho recomendado

### Milestone aberta com a 35 em andamento (29/12/2026)

- **Questão**: a rule `scope-confirmation` pede uma entrega por vez, e a milestone 35 está aberta na outra sessão.
- **Opções**: 1) abrir a 37 agora, como milestone de tema (sem número de entrega); 2) esperar a 35 fechar.
- **Escolhida**: 1.
- **Por quê**: o mantenedor pediu milestone e issues próprias para este trabalho depois da entrega anterior, já concluída, e as duas frentes não dividem arquivos de código. Ele é avisado na mensagem seguinte.

### O endereço do `access` fica fixo, e a troca é na integração (29/12/2026)

- **Questão**: a volta atrás aprovada era "apontar o SSM de novo para a Lambda", mas o endereço é gravado no deploy de 8 leitores (levantamento, "O endereço no SSM").
- **Opções**: 1) voltar pelo SSM e refazer 8 deploys; 2) a API do Terraform tem endereço fixo e escolhe entre o ECS e a Lambda pela integração da rota, por uma variável.
- **Escolhida**: 2.
- **Por quê**: a volta vira uma aplicação só, sem tocar em quem chama. Custa uma integração temporária com a Lambda, que sai junto com ela.

### Balanceador e VPC Link na plataforma, listener e API no ambiente do serviço (29/12/2026)

- **Opções**: 1) tudo no ambiente `access`: um lugar só, mas o próximo serviço privado criaria outro balanceador; 2) balanceador interno, VPC Link e grupos de segurança em L1, listener e API em L4; 3) um módulo novo para a entrada inteira.
- **Escolhida**: 2.
- **Por quê**: o ADR 0009 põe rede e balanceador em L1 e a regra do serviço em L4, e o módulo `alb` já existe. O custo é acrescentar a ele o modo interno.

### Um listener por serviço, com encaminhamento padrão (29/12/2026)

- **Opções**: 1) listener compartilhado, com regra por host; 2) listener próprio, sem regra.
- **Escolhida**: 2.
- **Por quê**: o Floci troca o `Host` pelo nome do balanceador nesse caminho (levantamento), e a regra por host nunca casaria.

### Porta 8081 no container (29/12/2026)

- **Opções**: 1) 8080 e um caminho de saúde próprio, como o BFF; 2) 8081, com o `/health` de sempre.
- **Escolhida**: 2.
- **Por quê**: o Floci deixa no balanceador o IP da instância que caiu (`envs/local/backoffice/main.tf:142-144`), e o caminho de saúde do Quarkus é fixado no build. A porta vem de `PORT`, que já é do contrato do ADR 0008.

### Dois recursos de serviço no módulo, com e sem escala (29/12/2026)

- **Questão**: a escala muda a quantidade de instâncias fora do Terraform, e a aplicação seguinte a desfaria.
- **Opções**: 1) ignorar a quantidade em todos os serviços do módulo: quebra a troca de modo do painel, que alterna entre 2 e 0; 2) um segundo recurso, só para o serviço com escala, que ignora a quantidade; 3) aceitar que cada aplicação volte ao mínimo.
- **Escolhida**: 2.
- **Por quê**: `ignore_changes` não aceita condição, e a 3 tiraria capacidade no meio de um pico. O custo é o bloco repetido no módulo.

### Escala por CPU, de 2 a 6 instâncias (29/12/2026)

- **Opções**: 1) CPU a 60%; 2) pedidos por instância, que exige um número medido em carga real.
- **Escolhida**: 1.
- **Por quê**: não há medição de carga para escolher o número da 2. O teto de 6 é um limite inicial, revisto quando houver medição.

### O alerta conta as instâncias pelas medidas da JVM (29/12/2026)

- **Questão**: o Floci não publica alvos saudáveis nem CPU, e o EventBridge dele não entrega em grupo de log (`EventBridgeInvoker.java:87-101`).
- **Opções**: 1) contar partidas e paradas no log: a escala para cima pareceria queda; 2) medidas da JVM por OpenTelemetry, que cada instância manda com o próprio identificador; 3) checagem HTTP do Collector no balanceador: mostra o serviço fora, e não uma instância.
- **Escolhida**: 2.
- **Por quê**: a extensão já está no serviço, o Collector já envia ao Prometheus, e as medidas trazem também a CPU e a memória que faltam no painel.

### Prova antes do código da entrada (29/12/2026)

- **Opções**: 1) escrever tudo e provar só na conferência final; 2) provar a entrada primeiro, com um roteiro pequeno.
- **Escolhida**: 2.
- **Por quê**: o resultado muda o desenho. Se perder pedido, o pacote inteiro muda.

### A prova usa o código real, e não recursos descartáveis (#304, 29/12/2026)

- **Questão**: um roteiro de prova criaria balanceador, API e serviço só para medir, e a remoção deles depende do mantenedor.
- **Opções**: 1) recursos descartáveis, removidos no fim; 2) escrever a entrada de verdade (#306, #305 e a parte da #308 que ela exige) e medir com ela, antes do resto.
- **Escolhida**: 2.
- **Por quê**: não deixa nada para limpar e mede o que vai ficar. Se a medida reprovar, o que se perde é o Terraform da entrada, ainda sem PR.

### Medidas da JVM só no build de container (#309, 29/12/2026)

- **Questão**: onde ligar as medidas por instância do `access`.
- **Opções**: 1) no `application.properties`, para os dois runtimes; a Lambda passaria a gravar eventos da JVM a cada partida; 2) no `build.gradle`, só com `-Pruntime=container`; 3) Micrometer, uma extensão nova.
- **Escolhida**: 2.
- **Por quê**: a Lambda não tem instância que dure e pagaria a partida mais lenta; a extensão já é dependência. A documentação do Quarkus marca as medidas por OpenTelemetry como prévia de tecnologia: por isso elas só alimentam painel e alerta, e nada do serviço depende delas.
- **Fonte**: `quarkus-opentelemetry` 3.40.1.2, modelo de configuração (`quarkus.otel.metrics.enabled` e `.exporter` são de build); guia de OpenTelemetry do Quarkus.

### As rotas da API privada saem do OpenAPI do `access` (#308, 29/12/2026)

- **Questão**: como listar as rotas sem abrir o que o serviço não publica.
- **Opções**: 1) prefixo com `{proxy+}`; abre método e caminho que não existem; 2) lista escrita no Terraform; segunda lista a manter; 3) lida do `openapi.yaml`, que o build do `access` grava e o git versiona.
- **Escolhida**: 3.
- **Por quê**: as 26 rotas de hoje são as mesmas do contrato, conferido por comparação; rota nova entra sozinha, e o `/health` fica de fora.

### Entrada privada como módulo próprio (#308, 29/12/2026)

- **Opções**: 1) recursos soltos no ambiente; sem teste; 2) módulo `private-http-api`, com testes de rota, de volta atrás, de criptografia e do registro de acesso.
- **Escolhida**: 2.
- **Por quê**: o ambiente que o usa nasce junto, como pede o `AGENTS.md` do Terraform, e a troca entre ECS e Lambda fica provada por teste.

### A API chama a Lambda por um papel, e não por permissão na função (#308, 29/12/2026)

- **Opções**: 1) `aws_lambda_permission`, gravada na função, que é do `serverless.yml`; 2) papel próprio com `lambda:InvokeFunction` só naquela função.
- **Escolhida**: 2.
- **Por quê**: mantém um dono por recurso (ADR 0004).

### A prova usa o state do checkout principal (#304, 29/12/2026)

- **Questão**: o state do Terraform local é um arquivo do checkout principal, e a prova roda antes do merge, por esta worktree.
- **Opções**: 1) provar só com o código na `main`; se reprovar, a entrada volta à decisão com o código já entregue; 2) copiar o state; o ambiente ficaria com dois; 3) aplicar daqui apontando para o arquivo do checkout principal, com cópia antes.
- **Escolhida**: 3.
- **Por quê**: o resultado decide o desenho, e o que se aplica é o que vai para a `main`. O Floci está reservado a esta sessão, e a outra foi avisada para não aplicar a plataforma até o merge.

### Padrão da troca é o container (#308, 29/12/2026)

- **Opções**: (a) `traffic_target` sem padrão, pedido a cada aplicação; (b) padrão `lambda` até a prova na `main`; (c) padrão `container`, com um alvo próprio para cada sentido.
- **Escolhida**: (c), com os alvos `traffic:lambda` e `traffic:container` no `infra-local-access`.
- **Por quê**: o estado declarado no código é o que se quer no ar; com (b), aplicar o ambiente devolveria o tráfego à Lambda sem ninguém pedir. O alvo próprio aplica só a entrada, não constrói imagem e levou 35 s em cada sentido (36 s para a Lambda, 35 s de volta, 26 rotas alteradas). Fonte: medição no Floci, 29/12/2026, 16:47.

### Porta 9401 do listener, drenagem de 30 s e carência de 60 s (#308, 29/12/2026)

- **Opções**: porta fixa por serviço numa faixa reservada, ou porta única com regra por host; drenagem e carência no padrão do módulo, ou ajustadas ao serviço.
- **Escolhida**: faixa 9400 a 9499, com a 9401 para o `access`; drenagem de 30 s; carência de 60 s.
- **Por quê**: o Floci troca o `Host` do pedido que vem da API, e a regra por host não casa. A drenagem cobre com folga o maior prazo de quem chama (5 s de leitura) e é igual ao `stopTimeout`. O Quarkus levou de 19 a 20 s para subir com 0,5 vCPU: com 30 s de carência, a máquina carregada derrubaria a tarefa nova. Fonte: log do serviço em `/ecs/access`.

### O endereço troca de dono com um intervalo sem o parâmetro (#308, 29/12/2026)

- **Opções**: (a) o `access` deixa de publicar os dois parâmetros, e o ambiente novo os cria em seguida; (b) importar os parâmetros para o state do Terraform antes do deploy; (c) nome novo de parâmetro, com os dois convivendo.
- **Escolhida**: (a).
- **Por quê**: (b) deixa dois donos no meio do caminho, e o deploy da Lambda apagaria o parâmetro já importado; (c) muda o contrato de sete consumidores. No intervalo, quem está no ar segue com o endereço que já leu, e um deploy de consumidor falha dizendo o parâmetro que falta.

### `moved` nos módulos que ganharam `count` (#306 e #307, 29/12/2026)

- **Opções**: recriar os recursos na primeira aplicação, ou declarar a mudança de endereço com blocos `moved`.
- **Escolhida**: blocos `moved` no `alb` e no `service-ecs`.
- **Por quê**: sem eles, o plano da plataforma destruiria o listener de redirecionamento do balanceador público. Com eles, o plano passou a 34 a criar e nenhum a destruir.

### Dois contornos do Floci na entrada (#308, 29/12/2026)

- **Opções**: esperar uma versão do emulador que não precise deles, ou contornar com variável que os desliga.
- **Escolhida**: contornar, com `listener_protocol = "http"` e `rewrite_request_path = true` só no ambiente local, marcados `WORKAROUND(floci-2.7.0)`.
- **Por quê**: o módulo nasce com o que vale na AWS (HTTPS com o nome conferido e sem reescrita), e o ambiente local desvia só onde o emulador obriga. Sem a reescrita, o serviço recebia `/$default/me` e respondia 404.

### Painéis do Grafana comprimidos na definição da tarefa (#309, 29/12/2026)

- **Opções**: (a) tirar painéis; (b) guardar os arquivos no S3 e baixá-los na partida; (c) comprimir com gzip dentro da definição.
- **Escolhida**: (c).
- **Por quê**: com os painéis novos, a definição chegou a 68.151 bytes, acima do limite de 64 KiB do ECS. (b) traz um bucket, uma permissão e uma falha nova na partida; (c) muda uma linha do comando e deixa folga.

### Lista fechada de medidas da JVM (#309, 29/12/2026)

- **Opções**: aceitar todas as `jvm.*`, ou só as usadas no painel e no alerta.
- **Escolhida**: `jvm.cpu.recent_utilization` e `jvm.memory.used`.
- **Por quê**: medida sem leitor só ocupa o Prometheus. A lista fica num lugar, o `filter/instance_metrics` do Collector, e acrescentar uma é uma linha.

### O smoke do `access` segue o cursor da busca (#310, 29/12/2026)

- **Opções**: limpar a tabela local, ou o roteiro seguir o cursor que a API devolve.
- **Escolhida**: seguir o cursor.
- **Por quê**: a busca lê no máximo 200 itens por pedido, e a tabela local tem 234. O defeito era do roteiro, que lia só a primeira página, e apareceria igual na Lambda.

### Checksums que faltavam na verificação de dependências (#305, 29/12/2026)

- **Opções**: desligar a verificação na construção da imagem, ou acrescentar os checksums.
- **Escolhida**: acrescentar os três que faltavam (`junit-bom` 5.13.3 e 5.9.2 e `opentelemetry-bom` 1.49.0).
- **Por quê**: a verificação protege contra dependência trocada. Os dois primeiros módulos foram conferidos com o Maven Central.

### A queda abrupta de uma instância fica como limite declarado (#304, 29/12/2026)

- **Opções**: (a) relatar o limite e levar a retentativa de quem chama ao mantenedor; (b) incluir a retentativa nesta entrega.
- **Escolhida**: (a).
- **Por quê**: a retentativa muda os seis serviços que consultam o `access`, fora dos 9 elementos confirmados. O balanceador cobre a parada e a versão nova sem perda; só a morte do processo sem aviso perde pedido, por cerca de 5 s.

### Aplicar de novo mantém quem está atendendo (#308, 29/12/2026)

- **Opções**: (a) manter o padrão `container` da entrada "Padrão da troca é o container" e avisar no runbook; (b) o ambiente registrar o destino no SSM e mantê-lo quando ninguém pede outro, como o `infra-local-backoffice` faz com a versão do painel.
- **Escolhida**: (b), que substitui aquela entrada. O parâmetro é o `access/api/traffic-target`, e só os alvos `traffic:lambda` e `traffic:container` o mudam.
- **Por quê**: com (a), depois da volta à Lambda, publicar a correção pelo `docker:run access` poria a versão ainda não conferida no ar. Achado da revisão do pacote. Provado no Floci: com a Lambda atendendo, a aplicação inteira não acusou mudança, e as 26 rotas continuaram nela.
- **Limite**: o Floci perde a descrição do parâmetro quando o valor muda, e a aplicação seguinte a repõe (uma mudança, sem efeito).

### O contrato espera a permissão da tarefa (#308, 29/12/2026)

- **Opções**: publicar o endereço com o serviço estável, ou com o serviço estável e a política da tarefa criada.
- **Escolhida**: a segunda.
- **Por quê**: a política é criada em paralelo com o serviço, e na primeira aplicação o endereço poderia sair antes de o `access` ler a tabela.

### O `access` entra no `local:provision` e no `local:destroy` (#310, 29/12/2026)

- **Opções**: deixar o ambiente fora dos dois, como a borda e a observabilidade, ou incluí-lo antes do `services` ao subir e depois dele ao destruir.
- **Escolhida**: incluir.
- **Por quê**: o `access` não é opcional, e o `run-worker` do `services` o consulta.

### A aplicação publica a imagem antes (#307, 29/12/2026)

- **Opções**: `apply` só com o `init`, ou dependendo do `docker:push-floci` do `access`, como no `services`.
- **Escolhida**: a segunda, e a volta de versão usa `--excludeTaskDependencies`.
- **Por quê**: a etiqueta da imagem muda com o conteúdo de `apps/backend`. Aplicado direto, sem a publicação, o Terraform pediu uma imagem que não existia, e a troca falhou no disjuntor do ECS, com a versão anterior no ar.

### O log de acesso da API privada fica sem leitor no ambiente local (#309, 29/12/2026)

- **Opções**: (a) incluir o grupo na lista do Collector; (b) documentar que ele fica vazio e onde o erro aparece.
- **Escolhida**: (b).
- **Por quê**: o Floci 2.7.0 aceita a configuração e não grava: nenhum evento depois de mais de 10 mil pedidos. O `502` e o `404` da API aparecem no log e no trace de quem chamou. Na AWS o grupo recebe as linhas.

### PR do pacote 1 pela #308, e a #303 aberta até o pacote 2 (29/12/2026)

- **Opções**: chave #303 no PR, que a fecharia, ou a chave de uma das partes.
- **Escolhida**: #308, a entrada privada, com a branch renomeada para `feat/GH-308-access-on-ecs` antes do primeiro envio.
- **Por quê**: a issue mãe só fecha com a retirada da Lambda (#311), e o `PR rules` pede a chave de uma issue que o PR fecha.

### Achados do Sonar no PR #312 (29/12/2026)

- **Questão**: cinco achados: três `shell:S7679` (parâmetro posicional sem variável local) no `lib.sh` e dois `docker:S8431` no `Dockerfile`.
- **Opções**: corrigir todos na causa, ou corrigir os de shell e aplicar aos dois de imagem a exceção do ADR 0015.
- **Escolhida**: a segunda, com o comentário que cita o ADR nos dois aceitos.
- **Por quê**: a imagem base fica por `tag@digest`, como manda a rule `security`; essa exceção é a que o mantenedor aprovou em 11/12/2026.

### Três ajustes antes de retirar a Lambda (#331 e #332, 29/12/2026, decisão do mantenedor)

- **Questão**: a primeira chamada em instância nova levou de 3,8 a 6,0 s, e `board`, `process`, `run`, `task` e `integration` esperam 5 s; a queda abrupta perdeu 129 de 916 pedidos.
- **Opções**: (a) aquecer a instância, comparar 0,5 com 1 CPU e repetir uma vez a consulta que falhar; (b) só aquecer; (c) seguir direto para a #311.
- **Escolhida pelo mantenedor**: (a), a recomendada.

### Dimensionamento do BFF e do `access` (#331, 29/12/2026, decisão do mantenedor)

- **Questão**: o painel tem 2 instâncias e o BFF, por onde ele fala com tudo, tem 1, o padrão do módulo, sem motivo registrado; o `access` escala de 2 a 6 com 0,5 CPU e alvo de 60%.
- **Opções apresentadas**: BFF de 2 a 4 e `access` de 2 a 3 com 1 CPU; os dois e os workers; só o `access`.
- **Escolhida pelo mantenedor**: nenhuma das três. "1-3 escalando em 70%", lida como valendo para os dois serviços da pergunta.
- **Painel**: perguntado depois se a escala também vale para ele, o mantenedor escolheu manter as 2 instâncias fixas, a recomendada.
- **Consequência**: com o mínimo de 1, a queda abrupta da única instância deixa o serviço fora até outra subir, e a repetição da #332 não cobre esse intervalo. Substitui o mínimo de duas instâncias do escopo confirmado e o alerta de menos de duas.

### Medição de latência, Lambda e ECS (29/12/2026)

- **Regra do mantenedor**: a medição só vale com a máquina ociosa e um destino ligado por vez. A primeira, com os dois ligados, foi descartada.
- **Resultado** (`GET /me`, 1.500 pedidos por linha, nenhum erro, mediana e p95 em ms):

| Clientes | ECS já aquecido | Lambda        | ECS recém-ligado |
| -------- | --------------- | ------------- | ---------------- |
| 1        | 19,4 e 71,9     | 26,3 e 43,6   | 27,0 e 96,6      |
| 4        | 31,6 e 138,3    | 59,6 e 100,1  | 95,6 e 206,2     |
| 8        | 81,0 e 216,4    | 104,6 e 170,6 | 189,2 e 353,9    |

- **Leitura**: a mediana é inconclusiva, porque o ECS variou de 1,4 a 3 vezes entre as duas partes; o p95 foi melhor na Lambda em todas as cargas. A Lambda parada levou de 6,4 a 7,3 s na primeira resposta.
- **Substituída** pela medição de "Carga e consumo", feita depois com o tamanho escolhido.
- **Limites**: o ECS tinha 2 instâncias de 0,5 CPU, e a Lambda, 8 containers sem limite de CPU no Floci. Fora dos containers, a máquina usou de 1,0 a 1,8 processador.

### Como repetir a consulta (#332, 29/12/2026)

- **Questão**: que peça repete a leitura sem resposta nos cinco serviços Java.
- **Opções**: (a) `quarkus-smallrye-fault-tolerance`, anotação pronta, mas dependência nova em cinco serviços; (b) o operador de falha do Mutiny, já presente, numa função da lib `rest-errors`, que os cinco já usam; (c) o trecho repetido em cada `AccessGrants`.
- **Escolhida**: (b).
- **Por quê**: uma regra só, com teste próprio e sem dependência nova. O cliente do `access` continua em cada serviço: juntá-lo numa lib não faz parte da #332.

### Repetição sem pausa (#332, 29/12/2026)

- **Questão**: a issue pedia "com espera curta e variável" antes da segunda tentativa.
- **Opções**: (a) pausa curta e variável; (b) sem pausa.
- **Escolhida**: (b), uma mudança em relação ao texto da issue, que foi atualizado.
- **Por quê**: é uma tentativa só, e o balanceador manda o pedido seguinte para outra instância. A pausa trocaria a linha de execução, e o id do pedido e o trace se perderiam. O `WriteAttempts` (ADR 0037) já repete assim. **Limite**: com uma instância só no ar, a segunda tentativa encontra a mesma falha.

### O que conta como sem resposta (#332, 29/12/2026)

- **Opções**: repetir toda falha; repetir só a conexão recusada ou encerrada e o `502`, `503` e `504`; incluir o prazo de leitura estourado.
- **Escolhida**: a segunda.
- **Por quê**: `4xx` e `500` são respostas do serviço, e duas esperas de 5 s passariam do prazo de quem chamou. O `run-worker` fica fora, porque o Temporal já repete a atividade. No BFF, a repetição fica por fora do trace, para cada tentativa ter o próprio trecho.
- **Correção no caminho**: a primeira versão procurava o `IOException` dentro da `ProcessingException`, e os testes unitários imitavam essa forma. O cliente que devolve `Uni` entrega o `IOException` puro (`UniInvoker` do RESTEasy Reactive); o teste do `board` com a aplicação no ar acusou, e a regra e os testes foram corrigidos.

### Como aquecer a instância (#331, 29/12/2026)

- **Questão**: a primeira chamada levou 5,9 s; no trace, 3,7 s passaram na JVM antes da primeira ida ao DynamoDB, e a primeira leitura levou 0,9 s.
- **Opções**: (a) leituras com chaves que não existem, na partida, com a prontidão fora até terminarem; (b) um pedido HTTP da instância para ela mesma, que exige um token; (c) só mais CPU.
- **Escolhida**: (a), no `InstanceWarmUp`.
- **Por quê**: não grava nada, não precisa de credencial e usa as mesmas portas da consulta. A validação do token não é aquecida: um token com chave desconhecida forçaria a releitura das chaves do provedor e bloquearia outra por 10 minutos. A medição diz se ela faz falta.
- **Falha**: sem a tabela, a instância tenta de novo e continua fora, porque não responderia a consulta nenhuma. O provedor de identidade fora do ar não a segura: quem já tem cadastro entra sem ele.

### Alerta e prova com o mínimo de uma instância (#331, 29/12/2026)

- **Questão**: o alerta de menos de duas instâncias dispararia sempre, e a prova parava uma de duas.
- **Opções**: retirar os dois; adaptar os dois.
- **Escolhida**: adaptar. O alerta passa a ser de nenhuma instância no ar. A prova confere a versão nova com o mínimo e, para a parada de uma instância, sobe para duas e volta ao mínimo no fim.
- **Por quê**: sem o alerta, ninguém saberia que a autorização parou; e a escala leva o serviço a duas instâncias ou mais, situação que continua valendo provar.

### O BFF muda de recurso no Terraform sem ser recriado (#331, 29/12/2026)

- **Questão**: com a escala automática, o módulo `service-ecs` usa outro recurso para o serviço, e o Terraform apagaria e recriaria o BFF.
- **Opções**: recriar, com o painel fora por alguns segundos; bloco `moved` no ambiente.
- **Escolhida**: `moved`. O plano só é aplicado sem destruição do serviço.

### 1 CPU por instância do `access` (#331, 29/12/2026)

- **Questão**: 0,5 ou 1 CPU por instância, escolha que a #331 deixou para a medição.
- **Opções**: (a) 0,5 CPU e 1 GB; (b) 1 CPU e 2 GB, o mínimo de memória do Fargate para 1 CPU.
- **Escolhida**: (b).
- **Por quê**: uma instância de 1 CPU atendeu de 63% a 84% mais pedidos por segundo que uma de 0,5 (contra a média das duas partes de controle), e mais que duas de 0,5 juntas em todas as cargas. A subida do zero até a primeira resposta caiu de 22 e 25 s para 16 s. Uma de 1 CPU reserva no Fargate o mesmo que as duas de 0,5 do mínimo anterior.

### Carga e consumo, Lambda e ECS, um destino por vez (#331, 29/12/2026)

`GET /me`, 1.200 pedidos por linha, nenhum erro com limite de 60 s por pedido, das 19:39 às 20:10, com a máquina ociosa e a ordem 0,5 CPU, Lambda, 2 x 0,5, 1 CPU, 0,5 CPU, Lambda. As linhas com dois números são as duas partes de controle. Os 4 containers da Lambda com 1 cliente vêm do aquecimento, feito com 4 clientes, e não da carga da linha.

| Destino          | Clientes | Mediana (ms) | p95 (ms)  | Máximo (ms)     | Pedidos/s   | Containers | Memória no pico (MB) |
| ---------------- | -------- | ------------ | --------- | --------------- | ----------- | ---------- | -------------------- |
| Lambda           | 1        | 27 e 28      | 47 e 49   | 148 e 1.039     | 34,3 e 32,6 | 4          | 681 e 674            |
| Lambda           | 4        | 56 e 55      | 103 e 85  | 239 e 253       | 66,3 e 70,4 | 4          | 709 e 707            |
| Lambda           | 8        | 119 e 116    | 215 e 215 | 16.138 e 16.146 | 41,4 e 42,2 | 8          | 1.362 e 1.357        |
| Lambda           | 12       | 198 e 196    | 334 e 349 | 18.304 e 18.248 | 22,1 e 22,3 | 12         | 1.998 e 1.989        |
| ECS, 1 x 0,5 CPU | 1        | 28 e 51      | 101 e 121 | 843 e 1.022     | 21,4 e 16,4 | 1          | 246 e 236            |
| ECS, 1 x 0,5 CPU | 4        | 106 e 112    | 209 e 286 | 399 e 1.230     | 29,7 e 26,5 | 1          | 251 e 240            |
| ECS, 1 x 0,5 CPU | 8        | 202 e 214    | 335 e 397 | 605 e 1.055     | 36,1 e 31,3 | 1          | 263 e 253            |
| ECS, 1 x 0,5 CPU | 12       | 288 e 302    | 405 e 488 | 686 e 708       | 44,1 e 37,9 | 1          | 264 e 254            |
| ECS, 2 x 0,5 CPU | 1        | 33           | 145       | 939             | 20,6        | 2          | 441                  |
| ECS, 2 x 0,5 CPU | 4        | 101          | 272       | 1.186           | 33,1        | 2          | 459                  |
| ECS, 2 x 0,5 CPU | 8        | 181          | 378       | 526             | 44,0        | 2          | 470                  |
| ECS, 2 x 0,5 CPU | 12       | 204          | 457       | 1.288           | 52,1        | 2          | 471                  |
| ECS, 1 x 1 CPU   | 1        | 26           | 76        | 186             | 30,8        | 1          | 232                  |
| ECS, 1 x 1 CPU   | 4        | 85           | 112       | 980             | 51,6        | 1          | 243                  |
| ECS, 1 x 1 CPU   | 8        | 112          | 202       | 396             | 61,2        | 1          | 247                  |
| ECS, 1 x 1 CPU   | 12       | 177          | 260       | 365             | 73,4        | 1          | 251                  |

- **CPU dos containers e do Floci por pedido**, em ms, com 1, 4, 8 e 12 clientes: Lambda (primeira parte), 79, 84, 148 e 273; ECS com 1 CPU, 90, 59, 49 e 42. Com 1 cliente, o ECS gastou mais. Os valores incluem o gasto do Floci parado. Parados, os dois ficam entre 1,35 e 1,46 processador, quase tudo do próprio Floci.
- **Depois da carga, parado**: a Lambda manteve 8 containers e 1,4 GB; o ECS, 1 container e 249 MB.
- **Primeira resposta**: Lambda parada, 5,9 e 6,2 s.
- **Os máximos de 16 a 18 s da Lambda são a abertura dos containers**, e não a resposta normal: 4 de 400 pedidos por rodada. Com o prazo de 5 s dos serviços, eles seriam perdidos: 16 em cada parte da Lambda, 32 no total, e nenhum no ECS. Com 8 clientes, só na primeira rodada; nas outras duas, de 59 a 72 pedidos por segundo e no máximo 309 ms, empatada com o ECS de 1 CPU (de 60 a 62 por segundo). Com 12, em todas, porque o ambiente local guarda no máximo 8 containers por função (`FLOCI_LAMBDA_WARM_POOL_MAX_PER_FUNCTION`): os 22 pedidos por segundo e os 273 ms de CPU dessa linha vêm desse limite.
- **O que ficou no ar depois da carga** também segue a configuração local: até 8 containers por uma hora (`FLOCI_LAMBDA_IDLE_TIMEOUT`).
- **Limites**: no Floci, a Lambda não tem limite de CPU, e o ECS tem. Só o `GET /me` foi medido, e não a carga vinda dos serviços. Com 8 e 12 clientes, o total de pedidos por segundo da Lambda inclui a abertura dos containers. Os números são do emulador, e não da AWS.

### O aquecimento não valida o token (#331, 29/12/2026)

- **Questão**: a validação do token, que o aquecimento não faz, ainda pesa na primeira chamada?
- **Opções**: (a) aceitar o que a medição mostrar; (b) aquecer também a validação, com um token próprio.
- **Escolhida**: (a).
- **Por quê**: na troca de versão com quatro clientes autenticados, 1.755 pedidos com limite de 5 s, nenhum se perdeu e o mais lento levou 1,95 s, contra 5,9 s antes. O aquecimento levou 6,2 s. Um token próprio exigiria credencial na instância para ganhar menos de 2 s, uma vez por troca.
- **O que apareceu**: a primeira tentativa do aquecimento pode estourar os 5 s do cliente do DynamoDB numa máquina disputada; a segunda resolve. O log passou de erro a aviso. Na subida do zero, o balanceador do Floci manda pedidos à instância que ainda aquece, porque não há outra.

- **Diferença em relação à issue**: a #331 pedia que o aquecimento incluísse a validação do token. O mantenedor aceitou ficar sem ela ao autorizar o merge.

### Rodadas de medição descartadas (#331, 29/12/2026)

- **Questão**: a primeira medição do dia, das 19:27, pegou a checagem do envio de outra sessão rodando ao mesmo tempo.
- **Opções**: aproveitar com ressalva; descartar e repetir com a máquina livre.
- **Escolhida**: descartar. O roteiro passou a esperar a máquina ociosa e a repetir a rodada com mais de 1,8 processador em uso fora dos containers.

### A queda abrupta fica para a conferência da entrega (#332, 29/12/2026)

- **Questão**: a #332 pede a queda abrupta medida de novo pela porta de um serviço, e isso exige implantar esse serviço.
- **Opções**: (a) implantar da branch e medir antes do merge; (b) medir na conferência única da entrega, com o código na `main`.
- **Escolhida**: (b), como manda a rule `local-ci-first`. No mesmo dia, o mantenedor encerrou as medições, e ela não será feita.

### Achado do Sonar no PR #363 (29/12/2026)

- **Questão**: `java:S1192`, o texto `warm-up` repetido na chave das leituras e no nome da verificação de saúde.
- **Opções**: reaproveitar a constante; separar os dois nomes.
- **Escolhida**: separar. São coisas diferentes que só tinham o mesmo texto: a chave das leituras passa a `nobody`.

### O limite de espera da prova passa a 5 s (#331, 29/12/2026)

- **Questão**: a prova contava como atendido o pedido que levasse até 10 s, e os serviços desistem em 5 s.
- **Opções**: manter 10 s; usar os 5 s de quem consulta.
- **Escolhida**: 5 s.
- **Resultado**: versão nova, 5.044 pedidos, 0 perdidos, recuperado em 21 s; parada de uma de duas instâncias, 4.958 pedidos, 0 perdidos, recuperado em 12 s.

### O build do `access` passa a ser só de container (#311, 29/12/2026)

- **Questão**: sem a função HTTP, o que fazer com a opção `-Pruntime=lambda`, que era o padrão do build e dos testes?
- **Opções**: (a) manter as duas; (b) só container, como o `run-worker`.
- **Escolhida**: (b).
- **Por quê**: com (a), a esteira testaria uma forma que ninguém implanta. Agora os testes rodam sobre o servidor HTTP que atende de verdade. Saem a extensão da Lambda, um dos dois locks, as opções do build nativo e o `GatewayRoutesParityTest`, que comparava as rotas do `serverless.yml` com o contrato; as rotas da API privada já saem do próprio `openapi.yaml`.

### A API privada perde a troca de destino (#311, 29/12/2026)

- **Questão**: manter no módulo `private-http-api` a integração opcional com a Lambda, para o próximo serviço que migrar?
- **Opções**: (a) manter no módulo e tirar só do `access`; (b) tirar do módulo também.
- **Escolhida**: (b).
- **Por quê**: não há outro serviço migrando, e código sem uso não se prova. Quem precisar o recupera do histórico do git.

### A sonda do Floci chama a função do `board` (#311, 29/12/2026)

- **Questão**: a sonda de orquestração chamava a Lambda Java do `access`, que deixa de existir.
- **Opções**: (a) retirar a verificação; (b) apontar para outra Lambda Java.
- **Escolhida**: (b), a do `board`, que também publica `/health`.

### A pilha antiga sai antes de a #311 entrar na `main` (#311, 29/12/2026)

- **Questão**: o `pnpm nx remove access` depende do `serverless.yml` do `access`, que a #311 apaga.
- **Opções**: (a) remover a pilha com o código que ainda tem o arquivo, depois de os leitores trocarem de endereço, e só então fazer o merge; (b) fazer o merge e apagar os recursos um a um, pela API.
- **Escolhida**: (a).
- **Por quê**: o alvo do repositório apaga a pilha inteira de uma vez, sem esquecer recurso. Antes, conferiu-se que ela só tinha a função, a API com as rotas, a role, o grupo de log e o parâmetro do ARN, e que nenhum container da função tinha sido aberto desde a subida do ambiente.

### Quem faz a análise imparcial, e o que se fez com os achados (29/12/2026)

- **Pedido do mantenedor**: uma análise imparcial dos efeitos de migrar o `access` e do dimensionamento do painel e do BFF, sem medição nova.
- **Opções**: (a) a própria sessão que fez a mudança; (b) um revisor que não participou, com os dados brutos e sem as conclusões prontas.
- **Escolhida**: (b), para quem julga não ser quem construiu. O texto está em [GH-303-analise-imparcial.md](./GH-303-analise-imparcial.md).
- **Conferência**: os pedidos acima de 5 s e a CPU ocupada foram recalculados a partir dos dados brutos e bateram.
- **Achados**: dez trechos do ADR 0066 e deste relatório diziam mais do que foi medido ou omitiam o que favorecia a Lambda. Todos foram corrigidos.

## Resultados da prova no Floci (29/12/2026)

Prova do pacote 1, com a configuração daquele momento: de 2 a 6 instâncias de 0,5 CPU e 1 GiB, antes do aquecimento e da repetição da consulta. O tamanho atual é de 1 a 3 instâncias de 1 CPU e 2 GiB.

| Situação                              | Pedidos    | Perdidos                                   | Tempo                                        |
| ------------------------------------- | ---------- | ------------------------------------------ | -------------------------------------------- |
| Parada de uma instância (`stop-task`) | 4.189      | 0                                          | 2 instâncias de volta em 15 s                |
| Versão nova (`force-new-deployment`)  | 4.875      | 0                                          | instâncias novas em 24 s                     |
| Queda abrupta (processo morto)        | 916        | 129 (123 com 502 e 6 sem resposta em 10 s) | cerca de 5 s, até o balanceador tirar o alvo |
| Volta para a Lambda                   | não medido | não medido                                 | 36 s, 26 rotas, mesmo endereço               |
| Retorno ao container                  | não medido | não medido                                 | 35 s                                         |

- Escala automática: com a CPU publicada em 95% (o Floci não a mede), o alarme disparou depois de 3 minutos, e o serviço foi de 2 para 4 e para 6 instâncias, o máximo.
- Aplicar de novo com a escala em 6 instâncias (carência de 30 para 60 s e definição nova da tarefa): a quantidade continuou em 6, em 62 s, com 246 pedidos e nenhum perdido; o plano seguinte não acusou mudança.
- Imagem ausente no ECR: a aplicação falhou pelo disjuntor do ECS, e as 6 instâncias da versão anterior continuaram no ar.
- Descida da escala: não medida, porque o alarme de CPU baixa pede 15 minutos seguidos.
- Alerta de instância fora: com uma instância só, ficou pendente em 2 min 33 s e disparou em 4 min 39 s.
- Smoke completo do `access` pela entrada nova: 116 de 116, o que prova as permissões no DynamoDB e no Cognito.
- Memória por instância: de 155 a 183 MiB, de 1 GiB.
- Primeiros pedidos depois da partida: a JVM fria segurou a fila por cerca de 3,4 s, com 0,5 vCPU.

## Conferência final no Floci (29/12/2026, 21:08 a 21:46)

Sem medição, por decisão do mantenedor. Código da `main` em `3405ed3f2`.

- **Leitores no endereço novo**: `process`, `task`, `board`, `run`, `integration` e `backoffice-bff` implantados de novo; `run-worker` e o BFF em container aplicados pelo Terraform. Todos passaram a ler a API privada.
- **Dimensionamento aplicado**: `access` e `backoffice-bff` de 1 a 3 instâncias. O BFF mudou de recurso no Terraform sem ser recriado: só a definição da tarefa foi trocada.
- **Smokes, 343 verificações e nenhuma falha**: `process` 117, `backoffice-bff` 66, `integration` 61, `board` 55, `run` 24 e `task` 20.
- **`integration`**: o smoke dele pede o `integration-consumer` com o destino local liberado. Ele foi implantado com a liberação e, no fim, devolvido à configuração original.
- **Lambda retirada**: a pilha `access-local` foi removida, e a API privada continuou a responder.
