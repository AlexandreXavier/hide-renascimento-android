# Imagens de ensaio da HIDE para Android

As imagens que os testes da HIDE para Android usam além das da HIDE web (`../web/`). As que se fazem melhor no momento, como uma fotografia grande ou uma imagem em Display P3, geram-se nos próprios testes.

| Ficheiro | O que prova |
| --- | --- |
| `capa.heic` | Uma capa HEIC de 640 × 640 px, como a câmara de um telemóvel grava, abre-se onde o sistema descodifica HEIC. Feita com `sips -Z 640` e `sips -s format heic -s formatOptions 60` a partir de `scripts/screenshots/serra.jpg` da HIDE para iPhone e iPad (`9c5480f`). |
