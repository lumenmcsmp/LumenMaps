LumenMaps
=========

![LumenMaps](docs/thumbnail.png)

**Report issues to:** https://github.com/lumenmcsmp/LumenMaps/issues

Turn any picture into Minecraft maps, like Image2Map but simpler. Pick an image, choose the size in maps, see a preview in the real map palette, and the server hands you the numbered maps.

## How to use
1. Bind a key in Controls > LumenMaps > "Open image to maps" (no default key), or type `/lumenui maps`.
2. Choose the image: **Browse...** (your system's file window), paste a file path or an `https://` link (plain `http://` is refused; files and downloads up to 32 MB) and press **Load**, or drag an image file onto the window. png, jpg, gif (first frame), bmp and tga work. The mod only reads the file you pick; it never writes anywhere.
3. Choose width and height (1 to 5 maps), how to fit (keep proportions with empty bars, crop to fill, or stretch) and dithering on/off. The preview shows exactly what the maps will look like.
4. **Create maps.** Your client converts the picture to map colors itself and sends it in small chunks. The server checks everything and gives you the maps (plain, unnamed). They arrive in order: the first one is the top-left tile. Hang them in item frames left to right, top to bottom.

Each map costs one empty map by default; ops (level 2 and up) create them for free. The screen says "free" or how many empty maps the chosen size needs. Without enough of them nothing is created or taken.

Maps are locked and do not track a position, so they never repaint themselves from the world.

## Requirements
- Server: the mod (Fabric API). Optional: a permission mod such as LuckPerms (fabric-permissions-api).
- Client: the mod and [LumenUI](https://github.com/lumenmcsmp/LumenUI) for the screen. A client without the mod simply has no screen; a modded client on a server without the mod only gets a short message.
- If the system file window does not open on your setup (no desktop Java module or no display), paste the path or drop the file instead.

## Server config
`config/lumenmaps.json`, read when the server starts (a file with broken JSON is left untouched, defaults apply and a copy is saved as `lumenmaps.json.broken`):

| Option | Default | Meaning |
|---|---|---|
| `enabled` | `true` | Master switch |
| `maxMapsPerImage` | `25` | Maps per picture (hard cap 64, each side at most 8) |
| `maxMapsPerPlayerPerHour` | `50` | Rolling hour per player, 0 = no limit |
| `costItem` / `costPerMap` | `minecraft:map` / `1` | Charged per map created (default: one empty map each). Empty item or 0 = free |
| `permission` | `lumenmaps.use` | Permission node (LuckPerms etc.) to create maps |
| `permissionOpLevel` | `0` | Without a permission mod: 0 = everybody, 1-4 = ops of that level |
| `freePermission` | `lumenmaps.free` | Players granted this node by a permission mod skip the cost |
| `freeOpLevel` | `2` | Ops of this level or higher skip the cost (5 = nobody). A permission mod that denies the node wins |
| `uploadTimeoutSeconds` | `60` | A silent upload is dropped |

## Safety
Network ids are versioned (`lumenmaps:begin_v2`, `chunk_v2`, `commit_v2`, `cancel_v2`, `answer_v2`, `cost_request_v1`, `cost_v1`). Chunks are exactly 4096 color bytes, at most 8 per tick per player, one upload at a time, a new upload at most once per second. Every byte must be a real map color, all chunks must be present, and permission, size, quota and cost are checked again at commit. Any violation drops the upload and tells the player in English or Spanish (by their game language).

Translations: en_us, es_ar.

## Build
`./gradlew build` (JUnit tests included; needs the LumenUI release jar in `libs/`). Headless server test with a real tick loop: `./gradlew runServerTest`.

License: MIT.
