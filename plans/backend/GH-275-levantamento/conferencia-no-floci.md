# Conferência da operação assistida no Floci (31/12/2026)

Feita pela tela, em `https://backoffice.localhost:3000`, com uma pessoa do espaço do piloto e as **respostas de teste** (modo determinístico). Nenhum fornecedor foi chamado e nada foi gasto.

O que esta conferência prova é o caminho inteiro da plataforma: tela, BFF, serviços, fila, consumidor, tempo real e registros. Ela **não** prova a qualidade nem o tempo de resposta de um modelo de verdade.

## O que foi provado

| Recurso                        | O que se viu                                                                                                                                           | Prova                                                        |
| ------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------ |
| Descrever processo             | Três rodadas, em 36,4 s, 25,5 s e 48,4 s. A prévia monta os blocos um a um, os 8 ficam na área visível, e aplicar, desfazer e refazer funcionam        | [proposta pronta](telas/descrever-proposta-pronta.png)       |
| Descrever a regra              | "A partir de mil vai para a Diretoria" vira proposta, com o valor interpretado (1.000) e as expressões de antes e de depois                            | [testar antes de aplicar](telas/testar-antes-de-aplicar.png) |
| Testar antes de aplicar        | Abre a simulação com a proposta, sem gravar nem publicar                                                                                               | a mesma tela                                                 |
| Expectativas com "acima de"    | Com `> 1000`, o caso de R$ 1.000,00 sai por "Demais" e aparece como **divergência** quando se espera "Valor alto"                                      | [divergência](telas/expectativas-divergencia.png)            |
| Expectativas com "a partir de" | Com `>= 1000`, só o caso de R$ 1.000,00 muda de saída, e os seis ficam como esperado                                                                   | [seis casos](telas/expectativas-a-partir-de.png)             |
| Entradas e trilha              | Valor 1000 informado; a trilha registra "seguiu por Valor alto", a condição `etapas.informar_pedido.valor >= 1000` e a abertura da Aprovação Diretoria | [trilha](telas/trilha-da-simulacao.png)                      |
| Explicar caminho               | Mostra o valor lido (300), a regra da versão 2, a saída tomada e as referências; com uma fonte fora do ar, diz o que faltou                            | [explicação](telas/explicacao-do-caminho.png)                |

A regra com `>= 1000` foi escrita à mão: a resposta de teste do modo determinístico propõe sempre `> 1000`, seja qual for o pedido. Se o modelo entende "a partir de" é o que a avaliação paga responde (passo 2.6).

## Sinais na pilha de observabilidade

Consultas do painel "Operação assistida" do Grafana, sobre as oito horas anteriores:

- sugestões: 49 prontas, 2 em andamento e 1 com tempo esgotado;
- etapas, no percentil 95: resposta em 48,7 s, fila em 11,8 s e primeira parte em 5,9 s;
- decisão da pessoa: 8 aplicadas e 4 descartadas;
- custo e tokens: zero, como se espera sem fornecedor;
- pedidos recusados, por motivo: `access_unavailable` 4, `assistance_disabled` 3, `internal` 2 e `not_found` 2;
- explicações: 15 parciais e 1 completa, com o motivo de cada limitação.

Sem ocorrência no período, e por isso sem prova: partes recusadas, retentativas, cancelamentos, disputas de escrita, gasto recusado e disjuntor aberto.

## O que quem avalia vai notar

- **Primeira visita lenta**: com as funções frias, as telas respondem 502 por até um minuto, e o primeiro pedido à assistência passou de um minuto. Aquecer antes, como diz o guia de quem avalia.
- **Explicação quase sempre parcial**: o motor registra a saída seguida, e não a avaliação da condição, e a tela diz isso.

## O que falta provar

- resposta de um modelo de verdade: fidelidade, custo, tempo e saída de rede da função (passos 2.6 e 2.7);
- piloto com as duas pessoas (parte 7).
