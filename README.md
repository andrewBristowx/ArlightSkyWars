# ArlightSkyWars 1.4.0

## Ciclo completo de arena en 1.4.0

- Scoreboard propio durante espera, cuenta regresiva, jaulas, combate y final.
- Restaura bloques rotos y colocados, explosiones, fuego, líquidos, pistones y cambios de entidades.
- Repone el estado original de cofres y contenedores registrados.
- Elimina entidades y objetos creados durante la partida únicamente dentro del radio de la arena.
- Envía a todos al spawn del lobby de ArlightCore al terminar, abandonar o cancelar el inicio.
- Restaura el scoreboard anterior al salir de SkyWars.
- Elimina automáticamente al jugador que cae bajo la altura configurada.
- Finaliza partidas atascadas al alcanzar el tiempo máximo configurable.

Las opciones nuevas se añaden automáticamente al `config.yml`. Revisa `game.cleanup-radius`,
`game.void-elimination-y`, `game.max-duration-seconds`, `return` y `scoreboard`.

Primer SkyWars FFA para una sola arena, integrado con ArlightCore 1.9.0.

Antes de comenzar se genera una jaula 3x4 alrededor de cada jugador. Durante la
cuenta final no pueden caminar, recibir daño, abrir cofres ni modificar bloques.
Al llegar a cero las jaulas desaparecen y se restauran los bloques que había antes.
El material global se cambia con `cage.material` en `config.yml`; por ejemplo
`GLASS`, `PINK_STAINED_GLASS` o `LIGHT_BLUE_STAINED_GLASS`.

## Configurar la arena

1. En el punto de espectadores: `/sw arena setspectator`
2. En cada isla: `/sw arena addspawn`
3. Mirando cada cofre o barril: `/sw arena addchest`
4. Verificar: `/sw arena info` y `/sw status`

Los jugadores esperan en el lobby compartido del Core. Al unirse se guarda su
inventario y reciben un libro explicativo y una cama roja para salir. Al salir se
restaura inmediatamente su inventario del Core.

La arena requiere al menos dos spawns. El máximo de jugadores y los tiempos se
configuran en `config.yml`.

## Añadir loot compatible con mods

Sostén el objeto exacto en la mano principal y ejecuta:

```text
/sw loot add <rareza> [peso] [cantidad-minima] [cantidad-maxima]
```

Ejemplos:

```text
/sw loot add COMMON 10 1 1
/sw loot add UNCOMMON 5 1 3
/sw loot add RARE 3 1 1
/sw loot add EPIC 2 1 1
/sw loot add ULTRA_RARE 1 1 1
```

La espada de dragón de Ice and Fire debe añadirse sosteniendo esa espada con
`/sw loot add ULTRA_RARE 1 1 1`. Se guarda el ItemStack completo en Base64, incluyendo
su metadata, encantamientos y componentes proporcionados por el servidor híbrido.

El peso final de una entrada es `peso-de-la-rareza × peso-del-objeto`. Por defecto,
COMMON tiene peso 60 y ULTRA_RARE peso 1.

Comandos adicionales:

```text
/sw loot list
/sw loot remove <id>
/sw loot clear confirm
/sw loot testfill
/sw join
/sw leave
```

`testfill` rellena inmediatamente el contenedor que estés mirando y permite revisar
la distribución sin comenzar una partida.

Los bloques colocados, rotos o destruidos por explosiones durante la partida se
restauran al finalizar, para poder reutilizar la misma arena.

## Compilar en IntelliJ

Primero instala ArlightCore 1.9.0 en el repositorio Maven local con `mvn install`,
y después compila este proyecto con `mvn clean package`.
## Mapas múltiples en 1.3.0

## Iconos de minijuegos en 1.3.1

Integra los caracteres del resource pack ArlightChat 1.4.0 en menús, objetos
del lobby, avisos de jugadores, cuenta regresiva, combate y victoria.

En 1.3.2 los iconos fuerzan blanco mientras se dibujan para conservar los colores originales
de sus texturas en títulos, lore, scoreboards y mensajes.

SkyWars FFA para Minecraft 1.21.1, Arclight/Paper, integrado con ArlightCore.

## Flujo de partida

- Una única cola global de SkyWars.
- Al entrar se guarda el inventario del Core y se entregan únicamente los objetos de espera.
- Al comenzar se elige un mapa habilitado, se vacía por completo el inventario y cada jugador aparece en una jaula.
- Al abrirse las jaulas se concede protección temporal contra la primera caída.
- Los eliminados pasan a espectador y no pueden modificar la arena.
- Al terminar se restauran bloques, líquidos, fuego, explosiones, cofres y entidades creadas durante la partida.
- Todos vuelven al lobby global con sus objetos del Core y sin volver automáticamente a la cola.

## Configurar el primer mapa

Los comandos siguientes editan el mapa seleccionado (`principal` por defecto):

1. Sitúate en el mundo de la arena y ejecuta `/sw arena setworld`.
2. En cada jaula ejecuta `/sw arena addspawn`.
3. En el punto de espectadores ejecuta `/sw arena setspectator`.
4. Mirando cada cofre o barril ejecuta `/sw arena addchest`.
5. Comprueba todo con `/sw arena info` y `/sw status`.

Para añadir otro mapa: `/sw arena create <id>`, configúralo y luego usa `/sw arena select <id>` para cambiar el mapa que estás editando. La selección aleatoria permanece desactivada hasta poner `maps.random-selection.enabled: true`.

## Loot modded

Sostén exactamente el objeto (incluido su NBT) y usa:

`/sw loot add <COMMON|UNCOMMON|RARE|EPIC|ULTRA_RARE> [peso] [mínimo] [máximo]`

Con `loot.include-defaults: true` se mezcla el loot incluido con el personalizado.

## Estadísticas

ArlightCore registra partidas, victorias, derrotas, abandonos y rachas. `/sw stats` muestra eliminaciones y muertes de SkyWars. No se registran tiempo sobrevivido, caídas al vacío ni cofres abiertos.


## Hotfix 1.6.2

Si el cliente era expulsado al entrar a la sala con `Failed to decode packet clientbound/minecraft:custom_payload`, la causa era el canal `arlightskywars:waiting` enviado como UTF-8 crudo. Esta versión añade el prefijo VarInt requerido por el `ByteBufCodecs.STRING_UTF8` del cliente.

## Actualización 1.6.3: cola persistente y regeneración automática

La pantalla de sala permanece abierta hasta que la partida inicia o el jugador pulsa
**Salir de la cola**. El botón **¿Qué es SkyWars?** explica el modo al pasar el cursor.

La regeneración ya no exige crear manualmente `skywars_template`. Si `template-world`
está vacío, el plugin guarda una plantilla interna en:

```text
plugins/ArlightSkyWars/templates/<id-del-mapa>/
```

La plantilla se crea automáticamente antes de la primera partida. Para reemplazarla
manualmente cuando el mapa esté totalmente limpio y vacío:

```text
/sw arena snapshot
```

Al terminar una partida, SkyWars prepara una copia temporal, descarga la arena sin guardar
los cambios y reemplaza su carpeta completa. Esto restaura bloques colocados o rotos,
líquidos, explosiones, cofres y entidades del mapa.
