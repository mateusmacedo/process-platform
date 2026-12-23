# GH-126: relatório de decisões

## Decidido pelo mantenedor

Definido antes da escrita, no escopo da issue #126 e do plano do tema:

- Loki no env `infra-local-observability`, e o Collector lendo os grupos de log do CloudWatch do Floci.
- Só serviço e nível viram rótulo; id nunca.
- O corpo do log é limpo no Collector antes do Loki, e um teste com token falso prova.
- Navegação do log para o trace e do trace para o log, e consultas prontas por `requestId` e de erros de um serviço.
- Sem mudar o contrato de log, sem envio direto por OTLP, sem retenção longa e sem AWS real.

## Escolhidas pelo caminho recomendado

### Como escolher os grupos lidos

- **Opções**: 1) `named`, com a lista de grupos; 2) um `autodiscover` só; 3) um receiver `autodiscover` por prefixo, gerado da lista.
- **Escolhida**: 3, com `/aws/lambda/`, `/ecs/backoffice-bff`, `/ecs/run-worker` e `/ecs/activity-worker` por padrão.
- **Por quê**: no `logs.go` 0.160.0, grupo `named` que não existe gera aviso e erro a cada ciclo, e o Floci guarda poucos eventos; o `autodiscover` aceita um prefixo só, e `/ecs/` incluiria os grupos da própria pilha (laço). O painel em desenvolvimento fica fora: o aceite cobre BFF, APIs e consumidores.

### Onde ficam os receivers

- **Opções**: 1) fixos no `collector.yaml`; 2) um modelo (`templatefile`) que gera um segundo arquivo de configuração.
- **Escolhida**: 2 (`config/log-sources.yaml.tftpl`), passado como segundo `--config`.
- **Por quê**: a lista de prefixos é variável, e o `${env:}` do Collector não gera chaves de mapa. O `validate-config.sh` renderiza o mesmo modelo com `terraform console`.

### Nível como rótulo

- **Opções**: 1) `severity_text_as_label`; 2) `groupbyattrs` no Collector, levando o nível a atributo de recurso, e `index_label` no Loki; 3) nível como metadado.
- **Escolhida**: 2, só com os níveis conhecidos, em maiúsculas.
- **Por quê**: a configuração do Loki 3.7 só aceita `index_label` para atributo de recurso; a 1 usa um campo que a própria documentação desaconselha e dá outro nome de rótulo. Restringir os valores impede rótulo arbitrário vindo do log.

### Nome do serviço

- **Opções**: 1) o nome do grupo inteiro; 2) o nome tirado do grupo (`/aws/lambda/<serviço>-<stage>-<função>` e `/ecs/<serviço>`).
- **Escolhida**: 2.
- **Por quê**: é o `service_name` que a pessoa procura.

### O que a limpeza do corpo tira

- **Opções**: 1) só `Bearer`, JWT e as chaves do pedido; 2) também o trecho `claims->{...}` das mensagens do validador de JWT.
- **Escolhida**: 2, com `code` e `state` presos à chave exata.
- **Por quê**: o `OidcProvider` 3.40.1.2 imprime o detalhe do erro do validador (`LOG.warnf("... has failed: %s.", detail)`), que pode trazer o token e as claims. Prender `code` e `state` preserva `statusCode` e `errorCode`.

### Onde a limpeza e o nível são aplicados

- **Opções**: 1) um `transform` só; 2) limpeza com `error_mode: propagate` e, depois dela, a derivação do nível com `ignore`.
- **Escolhida**: 2.
- **Por quê**: linha que não é JSON (START, END, REPORT) não pode recusar o lote, porque o receiver não avança a janela e relê o trecho a cada ciclo; a limpeza precisa falhar fechada.

### Leitura inicial

- **Opções**: 1) padrão (desde o início); 2) `initial_lookback` curto.
- **Escolhida**: 1.
- **Por quê**: o padrão (`logs.go`, `initialStartTime`) faz o grupo recém-descoberto ser lido inteiro, e o Floci guarda pouco. Custo: depois de reiniciar, o Collector relê tudo; o Loki descarta a linha repetida com a mesma hora.

### Endereço do Floci

- **Opções**: 1) fixo na configuração; 2) variável que liga `AWS_ENDPOINT_URL` e as credenciais fictícias na tarefa.
- **Escolhida**: 2 (`aws_endpoint_url`, nula no módulo).
- **Por quê**: desliga por variável, como pede o contorno; é o padrão do `run-worker`.

### Entrega da configuração do Loki

- **Opções**: 1) imagem derivada; 2) o mesmo container gravador do Tempo, com `EC2`.
- **Escolhida**: 2.
- **Por quê**: a imagem oficial fica sem modificação, e o caminho já foi provado com o Tempo.

### Retenção

- **Opções**: 1) sem retenção (só dados efêmeros); 2) compactor com retenção de 24 h.
- **Escolhida**: 2.
- **Por quê**: o pedido é retenção curta; 24 h é o período do índice, o mínimo.

### Consultas prontas

- **Opções**: 1) consultas escritas no guia; 2) dashboard provisionado com o `requestId` e o serviço como variáveis.
- **Escolhida**: 2.
- **Por quê**: a pessoa abre e digita o id.

### Trace para log

- **Opções**: 1) `tracesToLogsV2` pelo mapeamento de tags; 2) consulta própria, por filtro de linha com o `traceId`.
- **Escolhida**: 2.
- **Por quê**: o id não é rótulo, o campo muda de nome entre Go e Quarkus, e o nome do serviço no trace pode não ser o do grupo.

### Permissão de leitura do Collector

- **Opções**: 1) as ações de log sobre `*`; 2) `DescribeLogGroups` sobre os grupos da conta e `FilterLogEvents` só sobre os prefixos lidos.
- **Escolhida**: 2.
- **Por quê**: o `logs.go` 0.160.0 só chama essas duas; a listagem não se restringe por grupo.

### Proteção contra laço

- **Opções**: 1) só documentar os prefixos proibidos; 2) validação na variável que recusa prefixo que alcance os grupos da pilha.
- **Escolhida**: 2.
- **Por quê**: `/ecs/` parece razoável e faria o Collector ler o que ele gera.

### Teto e tipo da tarefa do Loki

- **Opções**: 1) 128 MiB; 2) 256 MiB; 3) 512 MiB.
- **Escolhida**: 2, em `EC2` (tarefa de 384 MiB com o gravador), variável `loki_memory`.
- **Por quê**: a prova da #117 mediu de 44 a 58 MiB.

### Porta do Loki no security group

- **Opções**: 1) alargar a regra interna 3200-4318; 2) regra própria para a 3100.
- **Escolhida**: 2.
- **Por quê**: não muda a regra que já existe.

### Funções dos scripts que consultam a pilha

- **Opções**: 1) repetir no smoke e na medição; 2) `scripts/lib.sh` com o que os dois usam.
- **Escolhida**: 2.
- **Por quê**: o acesso ao Grafana e ao CloudWatch é o mesmo nos dois.

### Como o smoke e a medição gravam o log

- **Opções**: 1) invocar um serviço real; 2) `aws logs put-log-events` num grupo de teste sob `/aws/lambda/`, apagado no fim.
- **Escolhida**: 2.
- **Por quê**: controla o horário do evento, não depende de serviço implantado e exercita o mesmo caminho de leitura.

### Como a medição produz o atraso

- **Opções**: 1) grupo novo direto com eventos atrasados; 2) aquecer o grupo, esperar um ciclo sem evento e gravar eventos com horário atrás da janela.
- **Escolhida**: 2, com 20 s de atraso por padrão, ajustável.
- **Por quê**: grupo novo é lido desde o início e a perda sairia zero sem significar nada (`logs.go`, `initialStartTime`).

### Como validar

- **Opções**: 1) alvos do Nx; 2) `terraform fmt`, `validate`, `test` do módulo e `validate-config.sh`, uma vez, pela trava.
- **Escolhida**: 2.
- **Por quê**: é o que o briefing pede. Ao todo foram três execuções: o teste de log direto, fora da trava, para conferir as expressões de limpeza antes de seguir, e duas pelo `v.sh`, porque a primeira reprovou num teste do módulo.

### Teste do comando do Collector

- **Opções**: 1) juntar a configuração de log no `collector.yaml` e manter a asserção; 2) mudar a asserção para os dois `--config`.
- **Escolhida**: 2.
- **Por quê**: a asserção antiga fixava um comando de um arquivo só, e o comando ganhou o segundo de propósito (a lista de receivers é gerada).

### Receiver provisório do pipeline de log

- **Opções**: 1) declarar o pipeline só no modelo gerado; 2) declarar no `collector.yaml` com o `otlp`, e o modelo trocar a lista de receivers.
- **Escolhida**: 2.
- **Por quê**: os processadores ficam no arquivo versionado, e os testes trocam o receiver do mesmo jeito. O Collector substitui listas entre arquivos, não soma.

### Padrão do endereço do Floci no env

- **Opções**: 1) nulo, ligado à mão; 2) `http://floci:4566` ligado por padrão no env (no módulo, nulo).
- **Escolhida**: 2.
- **Por quê**: o Floci é o único alvo do env.

### Como o dashboard chega ao Grafana

- **Opções**: 1) API do Grafana depois do apply; 2) arquivos de provisionamento gravados na partida, como os datasources.
- **Escolhida**: 2.
- **Por quê**: não há passo extra nem senha fora do container.

### Conferência dos rótulos no smoke

- **Opções**: 1) confiar na configuração; 2) o smoke ler `/loki/api/v1/labels` e recusar o que não for serviço ou nível.
- **Escolhida**: 2.
- **Por quê**: rótulo é requisito de privacidade e só se vê com o Loki no ar.

### `code` como código de erro e como credencial (23/12/2026, 04:39)

- **Questão**: a limpeza cortava todo valor de `code`, e o `activity-worker` e o `board-consumer` escrevem ali o código de erro estável. A consulta "erros de um serviço" perderia o motivo do erro.
- **Opções**: 1) cortar tudo: mais simples, e o motivo some; 2) cortar só valores longos: os códigos de erro chegam a 35 caracteres, como `inbound_integration_removal_pending`; 3) deixar passar só minúsculas com sublinhado, que é o formato dos códigos de erro, e cortar o resto.
- **Escolhida**: 3 (correção na revisão). **Por quê**: código de autorização e `state` são aleatórios e têm número, maiúscula ou hífen. O teste passou a cobrir os dois lados.

### Linhas do passado recusadas pelo Loki (23/12/2026, 05:00)

- **Questão**: na primeira subida, o Loki recusou quatro lotes (1463 linhas) com `entry too far behind`: ele só aceita a linha até metade de `max_chunk_age` (1 h, no padrão) mais velha que a mais nova do mesmo serviço, e o Collector lê na partida o passado de várias funções juntas.
- **Opções**: 1) aceitar a perda: quem sobe a pilha para investigar algo de duas horas atrás não acha; 2) um rótulo por função: mais fluxos, e a recusa continua dentro de cada um; 3) `time_sharding_enabled`: a documentação avisa que a linha antiga só aparece na busca horas depois; 4) `max_chunk_age` de 48 h, com `query_ingesters_within: 0`: a documentação desaconselha aumentar, pela memória; aqui há um processo só, 24 h de retenção e poucas linhas.
- **Escolhida**: 4. **Por quê**: é a que serve ao uso real da pilha local; depois dela, nenhuma linha recusada, com o Loki em 96 MiB. **Fonte**: log do Collector no Floci; documentação do Loki, `too_far_behind` e notas da 2.5.0 sobre `query_ingesters_within`.

### Quem confere a navegação (23/12/2026, 05:21)

- **Questão**: os links entre log e trace só aparecem na interface do Grafana, e a senha do administrador não deve ser lida.
- **Opções**: 1) conferir só a configuração dos datasources; 2) um usuário temporário, criado de dentro do container e apagado no fim.
- **Escolhida**: 2. **Por quê**: prova o clique nos dois sentidos sem expor a senha. O usuário foi apagado. **Fonte**: navegador, com o trace e a linha do smoke.
