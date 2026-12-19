# Historial de versiones

Formato basado en [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/). Versiones según [SemVer](https://semver.org/lang/es/).

## [Sin publicar]

### Cambiado

- Inicio rehecho al estilo del iPhone (19/12/2026): cuadrícula de 4 columnas con los iconos originales en color (recortados en cuadrado redondeado), varias páginas que se pasan deslizando, cápsula «Buscar» con lupa encima del dock (muestra los puntos de página al deslizar) y dock de cristal con 4 apps. Sustituye a la lista, la hora grande y las favoritas.
- Buscador a pantalla completa con el inicio difuminado detrás y los resultados en cuadrícula. Se abre tocando la cápsula o deslizando hacia abajo en el inicio. Como en el iPhone: campo abajo, junto al teclado; sin escribir, «Sugerencias» (las apps más usadas o las últimas abiertas, en una caja de cristal) y «Búsquedas recientes» (las 4 últimas, con «Borrar»).
- Modo edición (mantener pulsado un hueco vacío > «Editar pantalla de inicio», o desde el menú de una app): los iconos tiemblan, se arrastran a otra posición, a otra página (manteniéndolos en el borde) o al dock, y el «−» los quita del inicio (quedan ocultos) o los desinstala. «Listo» en la cápsula para terminar.
- Mantener pulsado un hueco vacío: editar, fondo de pantalla y configuración.
- Opción para usar los iconos minimalistas en el inicio (Configuración > Iconos).
- Carpetas como en el iPhone: en modo edición, soltar una app sobre otra crea una carpeta (el icono de destino crece para avisar) con un nombre según el tipo de apps (Juegos, Redes sociales, Productividad…); soltarla sobre una carpeta la mete dentro. Al tocarla se abre con el inicio difuminado, el nombre grande arriba y una caja de cristal redondeada con las apps de 3 en 3 (más de 9: páginas). Dentro se pueden abrir, reordenar o sacar arrastrándolas fuera. Tocar el nombre lo cambia; mantener pulsada la carpeta: editar, renombrar o deshacerla.
- «‹» arriba a la izquierda en el buscador, para salir.
- Animación al abrir una app (crece desde su icono) y al volver (el inicio se acerca), como en el iPhone.
- Página de widgets a la izquierda de la primera página, con la fecha arriba: «Añadir widget» enseña los widgets de cada app (con su tamaño); Android pide permiso la primera vez y, si el widget se configura, abre su pantalla. Cada widget va en una tarjeta de cristal; mantenerlo pulsado: subir, bajar o quitar.
- Biblioteca de apps después de la última página: buscador arriba y cuadros por tipo (Sugerencias, Añadidas recientemente, Redes sociales, Juegos, Entretenimiento, Música, Fotos, Productividad, Noticias, Viajes y Utilidades). Tres apps grandes se abren directamente; las pequeñas de la cuarta esquina abren el grupo entero.
- Widgets en cualquier pantalla de inicio (19/12/2026): mantener pulsado un hueco vacío > «Añadir widget» lo pone arriba de esa página, ocupando su tamaño en la cuadrícula (p. ej. 3×2), y las apps se colocan alrededor. En modo edición se arrastra a otra posición o página. Mantenerlo pulsado: editar, llevarlo a la página de widgets o quitarlo; desde la página de widgets, «Llevar a la pantalla de inicio».
- Buscador en la galería de widgets: busca por nombre del widget y de la app, y entiende sinónimos en español e inglés («tiempo» encuentra los de clima o weather, «reloj» los de clock o alarma, «calendario», «música», «notas», «batería»…).
- Ocultar widgets de la galería: mantener pulsado uno lo selecciona, tocar otros (o el nombre de una app, para todos los suyos) añade más, y «Eliminar» hace que no vuelvan a salir. «Restaurar todos los widgets», al final de la lista, los recupera.
- Al elegir un widget, también desde la página de widgets, la galería se cierra y se ve en la pantalla de inicio.
- Cristal líquido, como el «Liquid Glass» de iOS 26, en el dock, la cápsula, las carpetas, la biblioteca y los widgets: casi transparente, con un brillo arriba y un borde de luz.
- Dock de cristal de verdad: más ajustado a los iconos, con esquinas casi de cápsula, más transparente y con el fondo de pantalla difuminado detrás (Android 12 o posterior). La cápsula «Buscar», más pequeña y del mismo cristal.
- Los iconos que el sistema da ya dibujados (casi todos en HyperOS) llenan el cuadrado, en vez de verse pequeños sobre blanco.

### Corregido

- La galería de widgets tardaba en abrirse: las vistas previas se cargan aparte, en pequeño, y se guardan para la próxima vez.
- El inicio tardaba en aparecer: ahora salen primero los iconos originales, preparados en paralelo, y los minimalistas después.
- Las apps ya no cambian de sitio al arrancar ni al abrir el teclado: el orden guardado solo cambia al moverlas a mano.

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
