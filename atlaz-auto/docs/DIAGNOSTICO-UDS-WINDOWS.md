# ATLAZ Auto — mapa técnico inicial (31/12/2026)

Objetivo: diagnóstico próprio, multiveículo no futuro, começando pelo up! 1.0 TSI flex brasileiro 2015/2016. Ferramentas comerciais são referências funcionais, não fontes de código, interface ou catálogos proprietários. Nenhum DID Volkswagen específico foi confirmado para a ECU real. Nenhum hardware foi adquirido ou validado.

## Modo 01 (OBD-II genérico, J1979)

Os IDs abaixo são candidatos padronizados, não garantia de suporte. Verificar bitmaps e origem antes de usar. A/B são bytes da carga útil. As escalas de referência precisam seguir configuração da ECU: PID 4F A altera o máximo de lambda, D altera o máximo de MAP. O código omite as leituras dependentes quando não consegue determinar 4F. Não interpretar valor nulo como zero.

| Canal | PID | Unidade / escala | Implementação |
|---|---|---|---|
| Estado combustível | 03 | flags de malha, sistema 1 | captura |
| Carga | 04 | % A×100/255 | captura |
| Arrefecimento | 05 | °C A−40 | captura |
| Correção curta/longa B1 | 06 / 07 | % A×100/128−100 | captura |
| MAP | 0B | kPa absolutos; A padrão, 4F D se alterada | captura |
| RPM / velocidade | 0C / 0D | rpm (256A+B)/4; km/h A | captura |
| Avanço / ar admitido | 0E / 0F | graus A/2−64; °C A−40 | captura |
| Rail | 23 | kPa relativos 10×(256A+B) | captura |
| Barômetro | 33 | kPa absolutos A | captura |
| Sensor 1 banda larga | 24 / 34 | λ (256A+B)/32768 padrão; 4F A se alterada | captura de λ, não tensão/corrente |
| Lambda solicitado | 44 | λ mesma escala | captura |
| Teor alcoólico | 52 | % A×100/255 | captura, estimado ou medido pela ECU |

A interface atual lê cada campo em sequência e rejeita respostas múltiplas ou inconsistentes. Ainda não identifica a origem ECU de cada payload; mesmo respostas únicas a PIDs diferentes podem ter origens distintas. Por isso não calcula desvios de alvo x real, nem gera diagnóstico automático. A sonda pré-catalisador wideband é documentada para o up! TSI; não pressupor que todos os PIDs estejam disponíveis. Lambda é AFR real dividido pelo estequiométrico do combustível: >1 pobre, <1 rica, mas ideal depende do alvo, regime, partida, corte e outras condições. Não inferir adulteração de gasolina pelo teor alcoólico da ECU ou pela mistura, e não usar AFR fixo de gasolina em veículo flex. STFT positiva adiciona combustível, negativa retira, em malha fechada; LTFT representa adaptação histórica. Uma falha de ignição pode produzir excesso de oxigênio e simular mistura pobre. Registrar condição operacional e não classificar amostras isoladas.

## Evolução de leitura avançada

1. Transporte: manter interface de comandos restrita, separar ELM SPP/USB e USB-CAN com ISO-TP (ISO 15765-2). Identificar endereçamento e módulo e registrar respostas originais com timestamp, qualidade e unidade. Nenhum comando de atuação/escrita.
2. Diagnóstico de emissões: serviço 03 (armazenados), 07 (pendentes), 0A (permanentes), 02 (freeze-frame) e 06 (monitor). Interpretar framing/contagem e origem conforme protocolo. Modo 06 não garante contagem em tempo real por cilindro; só mostrar quando PID ou teste e escala estiverem validados. Capturar evidência antes de qualquer limpeza (bloqueada neste app).
3. UDS (ISO 14229-1): serviços de identificação e leitura autorizada por lista de DIDs conhecida por HW/SW/variant, sem sessão privilegiada e sem varredura indiscriminada. Validar definições em documentação licenciada ou exemplos públicos legítimos, simulação, e comparar offline com logs autorizados. Tratar negativa, timeout, multi-frame, origem, limite de taxa. Sem IDs inventados, sem cópia de ROD/ODX proprietários, sem desbloqueio.
4. Campos desejados específicos: rail alvo/real e baixa pressão quando disponíveis; pressão turbo alvo/real com referência absoluta/relativa explícita; posição wastegate; correções de ignição por cilindro; contadores de misfire e condições de monitor. Os respectivos DIDs/escala/validade ainda são desconhecidos; nenhum valor ou código foi inferido de outro motor.
5. Windows: núcleo de diagnóstico compartilhado ou contrato equivalente, caminho inicial simulador → driver documentado → bancada → veículo estacionado. Coleta dinâmica apenas em ambiente profissional quando seguro. Logs locais com exportação sem VIN ou outros identificadores por padrão; gráficos sincronizados e taxa de amostragem registrada.

## Interfaces candidatas para Windows (não é indicação de compra)

| Interface / abordagem | Vantagem | Limitação a validar |
|---|---|---|
| Adaptador Bluetooth atual | custo adicional zero; Android SPP | firmware, suporte a CAN/ISO-TP, cabeçalhos, timeouts e desempenho desconhecidos |
| ELM/STN USB (ex.: OBDLink EX) | USB, protocolos legislados e CAN; caminho para OBD genérico | produto voltado a Ford; não garante Volkswagen UDS/DIDs; fabricante alerta incompatibilidade de lote com alguns PCs |
| PCAN-USB (PEAK) + APIs PCAN-Basic/ISO-TP/UDS | APIs documentadas Windows, CAN 11/29 bits, opção isolada | conector D-sub não OBD pronto; requer cabeamento automotivo adequado, ver licença/driver/proteção e compatibilidade real |
| J2534 PassThru de fabricante com DLL oficial | abstração de transporte Windows e ISO 15765 | conformidade do modelo, bitness, licença/API, sessão, filtros e proteção precisam validar; não resolve DIDs |
| Ross-Tech HEX-V2 | referência para teste comparativo autorizado | interface licenciada destinada ao VCDS; fabricante não oferece pass-through serial geral; não é alvo do nosso software |

Nenhum cabo será comprado antes de o transporte existente ser comprovadamente insuficiente. Não usar adaptador passivo/improvisado, não desativar proteções, não acessar programação da ECU.

## Fontes consultadas e limites

- [SAE J1979-DA](https://saemobilus.sae.org/standards/j1979da_202510-j1979-da-digital-annex-e-e-diagnostic-test-modes) e [CSS Electronics – PIDs OBD2](https://www.csselectronics.com/pages/obd2-pid-table-on-board-diagnostics-j1979): padrão de emissões e escala. Consulta pública não substitui edição normativa aplicável ao veículo; não redistribuímos tabela integral.
- [J1979-DA 2011, PID 4F](https://zpost.com/forums/attachment.php?attachmentid=1460101&d=1468796937): escala customizada de λ; [J1979 2007](https://www.autonerdz.com/yabbfiles/Attachments/1979v3.pdf#page=144): escala MAP. Referências independentes para implementação incremental, a confirmar contra ECU.
- [O Mecânico / Bosch — injeção direta do up! TSI](https://omecanico.com.br/ed_289_injecaouptsi/): arquitetura do motor e wideband.
- [Ross-Tech – Advanced Measuring Values](https://www.register.ross-tech.com/vcds/tour/adv-meas-blocks.php), [Fuel Trim](https://wiki.ross-tech.com/wiki/index.php/Fuel_Trim_Info), [Misfire](https://wiki.ross-tech.com/wiki/index.php/Misfire_Diagnosis): conceitos, limites e comparação de medições; não usar IDs de outros modelos.
- [High Performance Academy – Logging](https://www.hpacademy.com/technical-articles/working-what-engine-data-should-you-be-checking/): contextualização de lambda, RPM, carga e pressões. [APR – Datalogging](https://dev.goapr.com/support/datalogging.php): abordagem de log VW turbo, não mapeamento do EA211.
- [VW Up Clube – problemas de injetores](https://www.vwupclube.com.br/printthread.php?tid=2478): relatos anedóticos de sintomas; não provam defeito crônico, escala, causalidade ou peça.
- [PEAK PCAN-USB](https://www.peak-system.com/products/hardware/external-pc-interfaces/pcan-usb/), [PCAN-PassThru](https://www.peak-system.com/products/software/development-packages/pcan-passthru-api/), [OBDLink EX](https://www.obdlink.com/products/obdlink-ex/), [Ross-Tech HEX-V2](https://www.ross-tech.com/vcds/hex-v2.php): especificações dos próprios fabricantes, sem verificação física.
