# Componentes Material 3 com a estrutura da HIDE para iPhone e iPad

A HIDE para Android repete a HIDE para iPhone e iPad em tudo o que é da HIDE: os ecrãs, a ordem dos passos, os textos, os estados, as secções, o verde de destaque (#2F4D47 no modo claro, #8FBFB4 no escuro) e o retrato do ícone. O que no iPhone é do sistema é aqui do Android: componentes Material 3, a fonte do sistema, Material Symbols, o gesto de voltar e os diálogos, folhas de partilha e seletores do sistema. A HIDE para iPhone e iPad é ela própria quase só iOS de série, por isso imitá-la ao pixel em Android seria imitar o iOS.

## Opções consideradas

- **Imitar o iOS em Android**: listas agrupadas, interruptores e barra de separadores ao estilo iOS, com Inter no lugar do SF. Ficava parecida nas capturas, mas estranha ao toque, e em luta com o gesto de voltar do sistema. O SF Pro e os SF Symbols só podem ser usados em plataformas da Apple.
- **Material You (cores dinâmicas).** Trocava o verde da HIDE pelas cores do papel de parede de cada pessoa.

## Consequências

- Cada ecrã é aceite comparando-o com a captura do iPhone do mesmo estado (`docs/reference/ios/`), em estrutura, textos e cor, e não em pixels; os estados sem captura comparam-se com o relatório de referência e o código SwiftUI.
- Cada componente iOS tem um equivalente Material fixado na spec; uma diferença que se note fica em `docs/parity.md`.
