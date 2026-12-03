# Copper Orbit

Mod para Minecraft Java 1.20.1, Forge 47.4.5 y Java 17. El controlador orbital está en Herramientas y utilidades en creativo. También se puede obtener con `/give @s modbase:orbital_controller`.

Equipa el controlador, apunta a un bloque visible y confirma con clic derecho. El círculo rojo marca el centro exacto del impacto. La primera cinemática, Amanecer Orbital, dura tres minutos. Empieza en órbita tras fijar el objetivo, sigue el pulso hacia el planeta a partir de 2:00 y regresa a Minecraft en 2:45. La cámara del último plano se ajusta al terreno cargado. Esc permite volver antes al control normal.

La secuencia es local a quien usa el controlador. La marca y los efectos visuales son temporales. Todos los efectos sonoros de la secuencia forman parte de su mezcla original de tres minutos. El mod interrumpe el audio normal del mundo durante la reproducción.

Desde `forge-1.20.1-base`, compila con `./gradlew build` o `gradlew.bat build` en Windows. GitHub Actions guarda el JAR como `mod-forge-1.20.1`.

Las fuentes para regenerar el mando, las texturas y el audio están en `tools/generate_assets.py`. Se requieren Python, NumPy, Pillow y FFmpeg para regenerar esos recursos. La compilación del mod usa los recursos incluidos.
