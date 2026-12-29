# Liquid Launcher

An Android launcher with a liquid-glass design, a glass keyboard and a built-in game, Glass Strike 3D.

## Build

    gradle assembleRelease

Needs JDK 17, Gradle 8.7 and Android SDK 34. No third-party libraries.

## Online play

Rooms go through a small relay server (`server/server.js`, run with `node server.js`). The app uses
`liquid-glass-6r3n.onrender.com` unless another address is typed in the game. Bluetooth play needs no server.

## Network use

Weather from Open-Meteo, music search and downloads from the Internet Archive, web search on Google when
you ask for it, and the relay server for online play and voice chat.

## Licence

Copyright (C) 2026 Lawrence. Released under the GNU General Public License, version 3 or later; see `LICENSE`.
The default wallpaper is generated artwork released under the same licence.
