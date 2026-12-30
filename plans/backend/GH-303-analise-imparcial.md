# Análise imparcial: access no ECS e dimensionamento do BFF e do painel

Base: `GET /me` no Floci 2.7.0, máquina de 8 CPUs, um destino ligado por vez, 1.200 pedidos por linha. A Lambda e o ECS de 0,5 CPU foram medidos duas vezes; o ECS de 1 CPU, uma. Depois da medição, às 21:45 de 29/12/2026, a função HTTP antiga do `access` foi removida, e os seis serviços que o consultam foram conferidos pelo endereço privado, sem falha.

## 1. Veredito

Para o `access`, o problema que motivou a mudança foi resolvido na carga testada: 1 container no lugar de até 12, cerca de 250 MB no lugar de até 2,0 GB e nenhum pedido acima de 5 s. O custo é uma instância sempre ligada, sem reserva no mínimo, e desempenho um pouco pior que o da Lambda com pouca carga. Parte do estresse medido vinha da configuração local da Lambda, mas não todo. O dimensionamento do BFF não tem efeito demonstrado: no Floci a escala automática não dispara sozinha, e não houve teste de carga.

## 2. O que melhorou

| Clientes | Containers (Lambda / ECS) | Memória no pico, MB | Processadores ocupados | p95, ms         | Pedidos/s    |
| -------- | ------------------------- | ------------------- | ---------------------- | --------------- | ------------ |
| 1        | 4 / 1                     | 663 a 681 / 232     | 2,7 / 2,8              | 47 a 49 / 76    | 33 a 34 / 31 |
| 4        | 4 / 1                     | 707 a 709 / 243     | 5,4 a 5,6 / 3,1        | 85 a 103 / 112  | 66 a 70 / 52 |
| 8        | 8 / 1                     | 1.357 a 1.362 / 247 | 6,1 / 3,0              | 215 / 202       | 41 a 42 / 61 |
| 12       | 12 / 1                    | 1.989 a 1.998 / 251 | 6,0 / 3,1              | 334 a 349 / 260 | 22 / 73      |

"Processadores ocupados" é o tempo de CPU dos containers e do Floci dividido pela duração. Cerca de 1,4 já é gasto com o ambiente parado. Os 4 containers da Lambda com 1 cliente vêm do aquecimento com 4 clientes, feito antes das rodadas.

- **Memória:** com 8 ou 12 clientes, o ECS usa de 5 a 8 vezes menos. A memória livre mínima da máquina confirma: cerca de 4,7 GB com a Lambda e 6,4 a 6,5 GB com o ECS.
- **CPU:** a partir de 4 clientes, o ECS ocupa cerca de metade. Com 8 clientes e os containers da Lambda já abertos, o custo por pedido é de 84 a 104 ms na Lambda e de 48 a 51 ms no ECS.
- **Pedidos acima de 5 s**, o prazo de quem consulta: na Lambda, 4 de 1.200 com 8 clientes (só na primeira rodada) e 12 de 1.200 com 12, com máximos de 16 a 18 s. No ECS, zero. Não houve erro de status em nenhum dos dois, mas o medidor esperava até 60 s.
- **Depois da carga, parado:** a Lambda manteve 8 containers e 1,4 GB; o ECS, 1 container e 249 MB.
- **Primeira resposta:** de 5,9 a 6,2 s com a Lambda parada. Na troca de versão com aquecimento, o pedido mais lento levou 1,95 s, com 1.755 pedidos e nenhum erro.
- **Contra o ECS anterior (2 de 0,5 CPU):** 1 de 1 CPU usou cerca de metade da memória (232 a 251 MB contra 441 a 471) e atendeu de 39% a 56% mais pedidos por segundo, reservando o mesmo total de CPU e memória.

## 3. O que piorou ou ficou igual

- **Pouca carga:** com 1 e 4 clientes, a Lambda teve p95 melhor. Com 4, teve também mediana melhor (55 a 56 ms contra 85) e mais vazão (66 a 70 contra 52 pedidos por segundo).
- **Carga média já aquecida:** com 8 clientes, depois da abertura, há empate (59 a 72 pedidos por segundo na Lambda, 60 a 62 no ECS).
- **Memória com um pedido por vez:** um container da Lambda usa cerca de 170 MB, e uma instância do ECS, cerca de 240 MB. A Lambda ainda podia zerar.
- **Ambiente parado:** a CPU ficou igual (1,35 a 1,46 processador), quase toda do Floci.
- **Resiliência:** com mínimo de 1, a queda da instância deixa a autorização fora até outra subir. A repetição da consulta não cobre esse intervalo.
- **Subida do zero:** a primeira resposta boa chegou 16 s depois do pedido de subida, com 502 e 503 antes dela. A Lambda respondia devagar, mas respondia.

### Quanto vinha da configuração local

O ambiente guarda até 8 containers por função (`FLOCI_LAMBDA_WARM_POOL_MAX_PER_FUNCTION`) por 1 hora (`FLOCI_LAMBDA_IDLE_TIMEOUT`).

- **Era configuração:** os 8 containers e 1,4 GB retidos por uma hora. Também o colapso com 12 clientes: o limite de 8 força 4 aberturas a cada rodada, e os 22 pedidos por segundo refletem a espera por elas.
- **Não era configuração:** um container por pedido simultâneo, a partida a frio de cerca de 6 s e o alto uso de CPU já com 4 clientes, sem abertura nenhuma.
- **Só ajustar as variáveis** seria mais barato de fazer, mas trocaria memória por partidas. Reduzir o tempo parado devolve memória depois do pico e aumenta as partidas a frio. Subir o limite para 12 deveria eliminar o colapso, com cerca de 2 GB no pico. Nada disso foi medido.
- O valor 8 foi escolhido de propósito, porque a tela do card faz até 8 pedidos simultâneos. As variáveis continuam valendo para as outras funções.

## 4. BFF e painel

- **BFF, de 1 fixa para 1 a 3, alvo de 70%:** no Floci a CPU do ECS não é publicada, então ele continua com 1 instância. O efeito local sobre o estresse é nulo, e também não há ganho de disponibilidade no mínimo.
- **Painel, 2 fixas:** não mudou. Parado, usa de 39 a 52 MB por instância; o BFF, cerca de 25 MB.
- **Mais de uma instância do BFF**, pela leitura do código, não impede o funcionamento:
  - a sessão fica em cookies, e a rotação do refresh token não está configurada;
  - o tempo real (SSE) retoma pelo `Last-Event-ID`, em qualquer instância;
  - o teto de log de eventos do navegador é por processo e, com 3 instâncias, pode até triplicar;
  - a descoberta OIDC é guardada por processo, sem efeito funcional.
- **Pontos de atenção:** conexões SSE abertas não migram para a instância nova (duram até 10 minutos). No desligamento, o código não cancela os fluxos; o esperado é estourar o prazo de 10 s e registrar erro. Isso não foi observado.
- Isso indica que escalar não deve quebrar a sessão. Não mostra que 1 a 3 com 70% seja o tamanho certo.

## 5. O que não dá para concluir, e por quê

- **Comportamento na AWS:** tudo foi medido no emulador, onde a Lambda não tem limite de CPU e o ECS tem.
- **Carga real:** só o `GET /me` foi medido, com os vizinhos pausados. A carga vinda dos outros serviços e das telas não foi reproduzida.
- **Diferenças pequenas:** os dois controles do ECS de 0,5 CPU diferem de 12% a 30%, e os da Lambda, pouco. O ECS de 1 CPU e o de 2 instâncias não tiveram controle.
- **Escala automática com o dimensionamento atual:** a prova registrada é da configuração anterior (2 a 6), com a CPU publicada à mão. A descida nunca foi medida.
- **Queda abrupta com 1 instância:** não foi medida. O número conhecido (129 de 916 perdidos) é de 2 instâncias de 0,5 CPU, antes da repetição da consulta.
- **Rodada descartada:** a pasta tem só dois arquivos vazios. O motivo (outra sessão compilando) é coerente com a regra de máquina ociosa, mas não há dados para auditar, e nenhum resultado medido se perdeu nela.

## 6. Recomendações

1. **Manter o `access` no ECS com 1 CPU.** Atende o critério principal com folga na carga testada.
2. **Decidir conscientemente o mínimo de 1.** Se a autorização não puder parar, usar mínimo 2: custa cerca de 250 MB a mais no ambiente local e o dobro da reserva na AWS.
3. **Tratar o BFF 1 a 3 como configuração ainda não provada.** Antes de confiar nela em um ambiente real, observar a CPU com as conexões de tempo real abertas e o desligamento de uma instância.
4. **Corrigir o ADR e o relatório de decisões** nos pontos em que afirmam mais do que foi medido, para a próxima decisão não partir deles.

## Situação das recomendações (29/12/2026)

- A 4 foi atendida: o ADR 0066 e o [relatório de decisões](./GH-303-relatorio-de-decisoes.md) foram corrigidos junto com a publicação desta análise.
- A 1 é o que está no ar. A 2 e a 3 dependem de decisão do mantenedor.
