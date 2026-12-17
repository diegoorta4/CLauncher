# Historial de versiones

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/). Versiones según [SemVer](https://semver.org/lang/es/).

## [Sin publicar]

### Cambiado

- Nuevo aspecto inspirado en iOS: fondo ligeramente oscurecido, fecha pequeña sobre una hora grande y fina centradas, buscador en cápsula con lupa, control segmentado «A–Z · Más usadas» y apps en tarjetas de cristal oscuro con esquinas redondeadas y líneas finas.
- En orden A–Z, las apps se agrupan por inicial, como los contactos.
- Las filas se iluminan al pulsarlas, la pulsación larga vibra y la lista se difumina al pasar bajo el buscador.
- Diseño de inicio «B»: la fecha sola arriba y, justo debajo, las favoritas; la hora va de fondo, grande, gruesa y estirada en vertical, fija detrás de la lista. Tarjetas de cristal oscuro (30 %) que se distinguen bien y dejan ver la hora.
- Letra Inter (SIL Open Font License 1.1) en toda la app.
- El botón de CLauncher de arriba a la derecha pasa a ser la «C» con punto en trazo blanco, sobre cristal como el buscador.
- La fecha también va fija de fondo, como la hora: se sigue viendo al recorrer la lista.
- Menús al estilo del iPhone: el del botón de CLauncher, el de mantener pulsada una app y el del dock se abren junto a lo pulsado, con texto a la izquierda, icono de línea a la derecha y el fondo difuminado.
- Configuración a pantalla completa, como la app Ajustes del iPhone: título grande, grupos en tarjetas, interruptores verdes y páginas con «‹» para volver. Las apps ocultas se eligen con un interruptor por app, y la app del dock en una lista.

### Añadido

- Estrella a la derecha de las apps favoritas, también en la tarjeta de favoritas.
- Dock fijo abajo con 4 huecos de apps. De partida: teléfono, Chrome, WhatsApp y cámara. Tocar abre la app; mantener pulsado permite cambiarla, quitarla o ver su información; un hueco vacío muestra «+» para elegir app. Se esconde al buscar o con el teclado abierto.
- Iconos del dock minimalistas: blancos, de una tinta, sobre círculos de cristal (el icono temático de cada app; si no lo tiene, su inicial). Se puede volver a los originales desde el menú de CLauncher.
- Iconos minimalistas también en la lista, a la derecha de cada app (después de la estrella).
- Las apps sin icono temático tienen igualmente su icono minimalista: CLauncher separa el dibujo del fondo del icono original y lo pasa a blanco. Si no se puede (o es un logo muy alargado), sale la inicial en un círculo fino.
- Iconos de línea propios de CLauncher para apps de sistema sin icono temático (cámara, galería, ajustes, teléfono, mensajes, contactos, reloj, calculadora, calendario, notas, archivos, descargas, tiempo, grabadora, brújula, seguridad, temas, vídeo, música, escáner y tienda de Xiaomi, y algunas de Samsung y Android).
- Paquetes de iconos de Google Play (formato ADW/Nova): si se elige uno, sus iconos se usan en blanco.
- Configuración en el menú de CLauncher, con el apartado «Iconos»: estilo del dock, iconos en la lista y paquete de iconos.
- «Cambiar icono» al mantener pulsada una app (o en el dock): automático, inicial o uno de 37 iconos de línea de CLauncher (mando, corona, rayo, trofeo, estrella, corazón, carrito, globo…).
- «Desinstalar» en el menú de mantener pulsada una app, en rojo como en iOS (no sale en las apps de sistema). Abre la confirmación de Android; la lista se actualiza sola.
- Vista de apps en cuadrícula, 4 por fila, como un móvil normal (Configuración > Vista de apps): cuadrados de cristal claro con el icono minimalista en blanco y el nombre debajo; también con los iconos originales. La lista sigue siendo la vista de partida.
- Dos paquetes de iconos incluidos, sin activar: Arcticons (iconos de línea blancos, CC BY-SA 4.0) y Lawnicons (Apache 2.0). Se eligen en Configuración > Iconos > Paquete de iconos, o app por app en «Cambiar icono», que ahora enseña el icono de esa app en cada paquete y permite buscar entre los más de 27 000 iconos.
- Los juegos cuyo icono no se puede pasar a blanco (como Brawl Stars o Clash Royale) llevan un mando en vez de la inicial.

## [0.1.0] - 2026-12-16

Primera versión usable, probada en un Redmi Note 13 5G (HyperOS 2, Android 15).

### Añadido

- Pantalla de inicio que se puede poner como predeterminada, con icono propio («C» abierta con un punto).
- Buscador fijo arriba, sin distinguir tildes; «Ir» abre la primera app.
- Reloj, fecha y apps favoritas.
- Lista de todas las apps, de la A a la Z o por más usadas (tiempo de uso de los últimos 7 días, con el permiso «Acceso al uso»).
- Menú al mantener pulsada una app: favoritas, renombrar, ocultar e información.
- Menú en el icono de CLauncher: apps ocultas y elegir pantalla de inicio.
- La lista se actualiza al instalar o desinstalar apps.
- Español e inglés.

[Sin publicar]: https://github.com/diegoorta4/CLauncher/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/diegoorta4/CLauncher/releases/tag/v0.1.0
