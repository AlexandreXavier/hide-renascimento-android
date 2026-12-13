# Sem rede e sem serviços da Google

A HIDE para Android não declara a permissão `INTERNET` e não usa nenhuma biblioteca proprietária da Google: nem Play Services, nem Firebase, nem ML Kit, nem Play Billing, nem análise ou relatórios de falhas. Assim, a promessa da HIDE para iPhone e iPad, «a HIDE não faz pedidos de rede», fica garantida pelo próprio sistema. Ler um QR faz-se com o CameraX, que é AndroidX e de código aberto, e com o leitor de QR do `hide-core`. A app é paga antes de instalar, a 2,99 €, sem compras dentro dela, por isso dispensa o Play Billing.

## Consequências

- Uma dependência nova só entra se for de código aberto, com licença MIT, Apache, BSD ou CC0, e não precisar de rede.
- Não há relatórios de falhas automáticos: os problemas chegam pelas avaliações e pelo contacto de suporte, como no iPhone.
