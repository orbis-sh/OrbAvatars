# OrbAvatars

Multi-avatar mod for Hytale servers. Each account can create multiple avatars with their own appearance and native inventory, stored in an ECS component on the player.

Depends on [OrbWardrobe](../OrbWardrobe) for the wardrobe UI and rendered cosmetic thumbnails.

## How it works

- On join, players are moved into a temporary flat selection instance with the bundled room prefab (`SelectionRoom.prefab.json`) and preview mannequins for their saved avatars.
- The active avatar uses the player's live native inventory components. Inactive avatars store a BSON snapshot of all 8 native inventory sections and swap cleanly when switching.
- Outfit changes made in the selection wardrobe or via `OrbWardrobe` (like `/wardrobe` or a clothing shop) automatically save back to the active avatar.
- On disconnect or return to the world, the temporary selection instance is marked for removal once empty.

## Commands

- `/avatars` — open the avatar selection UI
- `/orbavatars` — print plugin status/version

## Build

Requires Java 25, Maven, `../../Server/HytaleServer.jar`, and a built `OrbWardrobe` JAR.

```sh
make test    # run tests
make build   # test, package, and copy JAR to ../../mods/
make format  # format with google-java-format --aosp
```

Build `OrbWardrobe` first before building `OrbAvatars`.
