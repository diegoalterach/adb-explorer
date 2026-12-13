# ADB Explorer (v0.1)

Explorador de archivos para Android TV por ADB. Java 17+, Swing, sin dependencias.

## Ejecutar

    java -jar adb-explorer.jar

Compilar desde el código:

    mvn package
    java -jar target/adb-explorer-0.1.0.jar

## Preparar la TV

Activar opciones de desarrollador: Ajustes > Acerca de > tocar 7 veces la compilación.

- Android 11 o superior: activar "Depuración inalámbrica". "Vincular con código" da IP, puerto y
  código para emparejar; el puerto para conectar es el de la pantalla principal (es distinto).
- Android 10 o anterior: activar la depuración por red / USB, saltar el emparejamiento,
  conectar a IP puerto 5555 y aceptar el cartel en la TV.

## Datos

En ~/.adbexplorer: history.txt y, si la app instaló adb, la carpeta platform-tools.

## Pendiente para próximas versiones

Progreso por porcentaje, renombrar, arrastrar y soltar, ordenar por columna.
