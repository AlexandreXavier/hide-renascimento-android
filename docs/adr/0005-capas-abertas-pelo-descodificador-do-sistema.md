# As imagens de cobertura abrem-se com o descodificador do sistema

Como a HIDE para iPhone e iPad e a HIDE para Mac, que usam o ImageIO, a HIDE para Android abre as imagens de cobertura com o descodificador do Android (`ImageDecoder`, ou `BitmapFactory` antes do Android 9). Pede sRGB, aplica a orientação EXIF e entrega ao `hide-core` RGBA sem alfa pré-multiplicado. As fotografias HEIC abrem onde o sistema as sabe abrir. Para não esgotar a memória, uma capa maior do que 2 560 px no lado maior é reduzida já na descodificação, e o `hide-core` faz a redução final para 1 280 px, como no iPhone. Extrair nunca passa por um bitmap: os bytes do ficheiro vão diretos para o leitor de PNG do motor.

## Opções consideradas

- **Os descodificadores em Rust da HIDE para Windows e Linux** (ADR-0007 delas). Davam os mesmos píxeis nas três HIDE de computador, mas não abrem HEIC, o formato das câmaras de muitos telemóveis Android, e vivem no crate `hide-pc`, junto ao resto do PC.

## Consequências

- A mesma capa pode dar píxeis ligeiramente diferentes no Android e noutra HIDE. Isso não afeta a compatibilidade: o que se lê é o PNG produzido, que é exato.
- Onde o sistema não abre HEIC, a capa é recusada com uma mensagem clara.
