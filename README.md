# Skin Changer (Fabric, Minecraft 26.3, solo cliente)

Pulsa **O** en el juego -> escribe un usuario -> **Aplicar**. Solo tú ves el cambio.
La tecla se puede cambiar en Opciones > Controles > Skin Changer.

## Compilar
Requiere JDK 25.
1. Si no hay wrapper: `gradle wrapper --gradle-version 9.6.0` (o copia el wrapper de https://fabricmc.net/develop/template/)
2. `./gradlew build`
3. El .jar queda en `build/libs/skinchanger-1.0.0.jar` (no uses el -sources). Ponlo en `mods/` con Fabric API.
