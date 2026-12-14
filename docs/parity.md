# Diferenças em relação à HIDE para iPhone e iPad

A HIDE para Android repete o comportamento pretendido da HIDE para iPhone e iPad v1.0.1 (`docs/reference/ios-v1.0.1.md`), não os seus defeitos. Cada diferença deliberada fica nesta tabela; as que pesam têm um ADR. Um defeito do iPhone encontrado pelo caminho entra na lista do fim, para se decidir o que fazer lá.

| Onde | HIDE para iPhone e iPad | HIDE para Android | Porquê |
| --- | --- | --- | --- |
| Aspeto | Formulários agrupados, SF, SF Symbols, cores do sistema | Componentes Material 3, fonte do sistema, Material Symbols, o mesmo verde de destaque, sem cores dinâmicas | ADR-0002 |
| Ícone da app | O retrato a toda a área, cortado pelo sistema em quadrado arredondado | Ícone adaptativo: o retrato inteiro na zona segura de 72 dp, com uma margem desfocada à volta, para que nenhuma máscara do launcher corte o rosto; nos ícones temáticos (Android 13+), o retrato em três formas planas, chapéu, cabeça e manto | Comportamento do sistema |
| Separadores | `TabView` em baixo no iPhone, em cima no iPad | Barra de navegação em baixo; navigation rail a partir de 600 dp | ADR-0002 |
| Voltar | Botão com chevron e gesto a partir da borda | Gesto e botão de voltar do sistema, com pré-visualização (predictive back) | ADR-0002 |
| Identidade | Sobrevive a apagar a app | Desinstalar apaga a identidade | ADR-0003 |
| «A minha identidade» (O meu código) | Explica que a identidade pertence ao dispositivo e não tem cópia | O mesmo texto, seguido de «Desinstalar a HIDE apaga a identidade: as mensagens destinadas a ela deixam de poder ser extraídas.» | ADR-0003 |
| QR (O meu código) | CoreImage, correção M, sem margem própria, num fundo branco de 12 pt de margem | Desenhado pelo motor (`hide-core`), correção M, com a margem de 4 módulos que os leitores pedem, no mesmo fundo branco; até 260 dp de largura | Spec (#1), «QR»: o motor desenha o QR em todas as HIDE |
| Lista de Contactos | «O meu código» e os contactos com chevron | Sem chevron, como as listas Material; o selo de verificado é o `verified` do Material Symbols | ADR-0002 |
| Contactos | `contactos.json` no contentor da app | `contactos.json` nos ficheiros da app, no mesmo formato. Passam na transferência direta entre telemóveis a partir do Android 12, e nunca na cópia para a cloud. Até ao Android 11 não passam em nenhuma das duas: aí só `allowBackup=false` garante que nada vai para a cloud, e corta também a transferência | ADR-0003 |
| «Adicionar contacto» | Folha com barra de navegação: «Cancelar» e «Guardar» em cima | Folha inferior do Material, com «Cancelar», o título e «Guardar» na mesma linha em cima | ADR-0002 |
| Colar código (Adicionar contacto) | `PasteButton` do sistema, sem aviso | Uma linha «Colar» com o texto do sistema; ao colar, o sistema avisa que a HIDE colou. Um código colado pelo teclado no campo também é conferido logo | Comportamento do sistema |
| «Ler QR» (Adicionar contacto) | Botão com `qrcode.viewfinder` por baixo de «Colar», e o rodapé que fala do QR, onde a câmara o permite | Uma linha «Ler QR» com o `qr_code_scanner` do Material Symbols, por baixo de «Colar», e o mesmo rodapé, em aparelhos com câmara | ADR-0002 |
| Permissão da câmara (Ler QR) | Pedida ao tocar em «Ler QR»; recusada antes, o texto vermelho «A HIDE não tem acesso à câmara…»; recusada no próprio pedido, nada | Pedida ao tocar em «Ler QR»; o mesmo texto vermelho quando é recusada, no pedido ou antes | Comportamento do sistema: depois de duas recusas o Android já não pergunta, e só o texto explica porque nada abre |
| Leitor de QR | Câmara em ecrã inteiro (`DataScanner`), que realça o QR que vê; «Cancelar» e o título «Ler QR» em cima; a legenda num material translúcido em baixo | Diálogo em ecrã inteiro com a pré-visualização da CameraX, sem realce do QR; «Cancelar» e o título ao centro em cima; a mesma legenda num cartão do Material translúcido em baixo. A câmara traseira, ou a da frente num aparelho que só tenha essa | O QR é lido pelo motor, imagem a imagem, e a CameraX não marca o que lê |
| «Mudar o nome» e «Substituir código» | Alerta com um campo de texto | Diálogo do Material com um campo de texto e os mesmos botões | ADR-0002 |
| «Apagar contacto» | Folha de confirmação com «Apagar» em vermelho | Diálogo do Material, com a mesma pergunta e a mesma explicação, «Apagar» na cor de erro e «Cancelar» | ADR-0002 |
| Número da verificação | `.title3` com algarismos de largura fixa | `titleLarge` em letra monoespaçada | Material 3 |
| Ligação de contacto | Abre a app em qualquer versão suportada | Abre a app só a partir do Android 15; antes abre a HIDE web | ADR-0004 |
| Capas HEIC | Abrem sempre (ImageIO) | Abrem onde o sistema as descodifica; noutros casos são recusadas com uma mensagem | ADR-0005 |
| Ler QR | Só em aparelhos com chip A12 ou mais recente, nunca no simulador | Em qualquer aparelho com câmara: a CameraX dá as imagens e o leitor do `hide-core` (rxing, uma versão em Rust do ZXing) lê o QR nelas, sem rede; num emulador, a câmara emulada não mostra QR | ADR-0006 |
| «Nova mensagem» | Aparece quando uma partilha é concluída ou a imagem fica em Fotografias | Aparece quando se escolhe um destino na folha de partilha ou a imagem fica na galeria | A folha de partilha do Android diz o destino escolhido, não se a partilha terminou |
| Colar imagem (Extrair) | `PasteButton` do sistema, cheio e com o texto na língua do sistema, sem aviso | Uma linha como «Fotografias» e «Ficheiros», com o texto da app, ativa só quando a área de transferência tem um PNG ou um JPEG; ao colar, o sistema avisa que a HIDE colou | Comportamento do sistema |
| «Fotografias» (Extrair) | `PhotosPicker` com o ficheiro original | O seletor de fotografias do sistema, que também dá o ficheiro original; num aparelho sem ele, o seletor de documentos, só com imagens | Comportamento do sistema |
| Erros (Extrair e capa de Ocultar) | Texto na cor normal, depois do triângulo | Texto e ícone `warning` na cor de erro do esquema | Spec (#1), «Aspeto» |
| «Para» (Ocultar) | `Picker` de menu: o nome escolhido à direita com `chevron.up.chevron.down`, e um menu com «Qualquer pessoa» e os contactos | Linha com o nome escolhido e «unfold_more», que abre um menu Material 3 com «Qualquer pessoa» e os contactos, com um visto no escolhido; «Adicionar contacto…» numa linha por baixo, como no iPhone | ADR-0002 |
| Destinatário com outro código | Volta a «Qualquer pessoa» (ver os defeitos, no fim) | Continua a ser o destinatário, com o novo código, como pede o #8 | Comportamento pretendido |
| Capa em HEIC (Ocultar) | Abre sempre | Abre onde o sistema a descodifica; onde não, explica que este Android não abre HEIC e pede JPEG ou PNG | Comportamento do sistema |
| Teclado (Ocultar) | Barra «OK» por cima do teclado, para o fechar | Sem barra: o teclado fecha-se com o seu próprio botão ou com voltar. A caixa da mensagem fica inteira por cima do teclado | Comportamento do sistema |
| Números (Ocultar) | «1280 × 960 px», «64 de 2560 bytes»: agrupados como a língua agrupa | Igual a partir do Android 11; no Android 8 a 10 o sistema agrupa todos os números de quatro algarismos («1 280») | Comportamento do sistema |
| Copiar mensagem extraída | Texto normal | Marcado como sensível, para o Android 13+ não o mostrar na pré-visualização da área de transferência | Comportamento do sistema |
| Guardar a imagem | «Guardar em Fotografias»; pede autorização «só adicionar» a Fotografias | «Guardar na galeria», em Imagens; grava sem permissão a partir do Android 10; no Android 8 e 9 pede a permissão de armazenamento | Comportamento do sistema |
| Abrir com «HIDE» na partilha | Extensão de partilha numa folha por cima da app de origem | Atividade em diálogo por cima da app de origem, com os mesmos estados e botões | Comportamento do sistema |
| «Fechar» na partilha | No canto da barra de navegação da folha, em cima | Botão de confirmação do diálogo, em baixo; tocar fora do diálogo ou voltar também fecha | Diálogo do Material 3 |
| Português | pt-PT | `values-pt`: um aparelho em português do Brasil também vê pt-PT | Escolha da HIDE para Android; falta confirmar o que o iPhone mostra em pt-BR |

## Defeitos encontrados no iPhone

- **Capa demasiado grande (Ocultar).** Uma capa acima de 64 MiB ou de 128 milhões de píxeis dá `IMAGE_TOO_LARGE`, cujo texto diz «O limite é de 20 MB e de 16 milhões de píxeis»: são os limites de Extrair, não os da capa. A HIDE para Android mostra o mesmo texto, como pede o #4, até se decidir o texto certo nas duas.
- **Destinatário com outro código (Ocultar).** O comentário de `HideView` diz que o destinatário acompanha um contacto com o nome ou o código mudado, mas a procura é pelo código antigo (`all.first { $0.code == recipient.code }`): com um código novo não o encontra, e «Para» volta a «Qualquer pessoa» sem aviso. A HIDE para Android acompanha o contacto também na mudança de código.
