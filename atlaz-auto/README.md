# ATLAZ Auto — diagnóstico automotivo independente

Projeto Android para diagnóstico **somente leitura**, inicialmente direcionado ao VW up! TSI Total Flex brasileiro (2015/2016). O adaptador Bluetooth disponível ainda precisa ser validado. Não depende de VCDS/ODIS para a leitura genérica OBD-II.

## Implementado (01/01/2027)
- Android Bluetooth Classic SPP/RFCOMM: seleção de dispositivo pareado, configuração ELM, captura sequencial, timeout de conexão/resposta e encerramento do socket. BLE não implementado.
- Modo 01: descoberta de suporte 00/20/40, configuração de escala 4F quando anunciada. 16 campos de diagnóstico (incluindo duas possíveis representações do mesmo sensor 1): malha de combustível, carga, temperatura, STFT/LTFT, MAP absoluta, RPM, velocidade, ignição, temperatura do ar, rail, barômetro, lambda solicitado, lambda sensor 1 e teor de álcool.
- Parser puro Java 17 e respostas simuladas; valores ausentes, inválidos e ambíguos não viram zero. Um valor zero válido permanece zero. Sem comandos de escrita.
- Modos 03/07/0A (armazenados, pendentes, permanentes), somente após confirmação de CAN ISO 15765-4 e formatação ELM. Modo 02, quadro 00: código associado informado pela ECU e, se anunciados, carga, temperatura, correções de combustível, RPM e velocidade. Sem dados não significa ausência de falhas. Respostas múltiplas ou segmentadas são rejeitadas nesta versão. Não há confirmação de origem comum entre PIDs do quadro.
- Interface simples de captura, não monitoramento contínuo. Sem atribuição individual de origem quando os cabeçalhos ELM estão desligados. Não correlaciona valores como se simultâneos.

## Ainda não implementado / validado
- Hardware real e APK em dispositivo; leitura de DTCs multi-frame/multi-ECU com cabeçalhos, quadros adicionais, modo 06, identificação de módulos, gráficos, histórico e exportação. Não declarar suporte antes de testar.
- UDS específico Volkswagen, identificação HW/SW da ECU e catálogo de DIDs verificados; Windows USB-CAN/J2534. Consultar [plano técnico](docs/DIAGNOSTICO-UDS-WINDOWS.md).
- Sem login obrigatório, assinatura ou Supabase para diagnóstico local. Multimídia fora do escopo.

## Testes
Na pasta `atlaz-auto`: `bash tests/run-core-tests.sh` (JDK 17+, sem Android ou dependências). Para build Android com SDK 35, JDK 17 e Gradle 8.9: `gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon`. O workflow precisa concluir antes de declarar build aprovado.

## Segurança
Usar com veículo estacionado em local protegido. Em caso de MIL piscando, perda intensa de potência, superaquecimento ou suspeita de vazamento, não ligar/acelerar para testar; procurar assistência. Não apagar DTCs, codificar, adaptar, fazer remap, flash ou atuar em componentes. As leituras de mistura são dependentes de temperatura, carga, estado da malha, combustível e estabilidade; não comprovam qualidade do combustível. Não confundir MAP absoluta com pressão de turbo. Não publicar VIN, endereços Bluetooth ou logs pessoais.

## Repositório
Alterações isoladas em `feat/atlaz-auto` / `atlaz-auto`, com workflow específico. A branch principal não é modificada nesta etapa.
