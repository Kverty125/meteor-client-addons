# Meteor Client Addons

Unofficial exploration utilities for Minecraft Java 1.21.11 and Meteor Client.

## Storage Survey

Enable **Exploration → Storage Survey** in Meteor and add the **Storage Survey**
element in the HUD editor. The panel ranks up to five loaded chunks by the number
of known chests, barrels, and shulker boxes. Each row shows the center coordinates,
storage count, and horizontal distance. Adjust **Min Containers** to filter rows.
The north-up grid shows candidates within five chunks of the player. Enable
**World Markers** to outline one nearby container per candidate chunk.

The survey uses block entities already present in the client world. A cluster is
a clue, and generated structures can also contain storage. Double chests count
as two blocks.

## Build and install

Use Java 21 and run `./gradlew build` (`gradlew.bat build` on Windows).
Copy the remapped JAR from `build/libs/` into the instance's `mods` folder
alongside Meteor. The build targets Meteor Client 1.21.11-86.
