# Changelog

## 0.3.0
- Commands: the mod's commands now live under `/lumenui` (see the table in LumenMC `docs/COMANDOS.md`). The old `/lumen*` roots are gone, with no aliases.

## 0.2.3
- Fixed: if you died while the last chunk was travelling, the server dropped the upload without answering and the screen kept saying "sending" until you left it. It now answers, so the screen can be used again.
- Fixed: closing the screen while an image was still loading could leave a preview texture registered that nobody released.
- The source box no longer gets a negative width on a very narrow window.

## 0.2.2
- Created maps no longer carry a custom name ("Image x,y"); they are plain filled maps. Delivery order and the chat message (first map = top-left corner, left to right, top to bottom) are unchanged.

## 0.2.1
- Ops create maps for free again (`freeOpLevel`, default 2). Everybody else still pays one empty map per map; the `lumenmaps.free` node keeps working.
- The screen shows "free" or the number of empty maps needed before creating (new ids `lumenmaps:cost_request_v1` / `cost_v1`).
- Fix: the "N maps (WxH)" line showed raw placeholders.

## 0.2.0
- Ops now pay the cost too (one empty map per created map by default). The `freeOpLevel` option is gone (an old value in the config is ignored and removed); only an explicit `lumenmaps.free` grant from a permission mod skips the cost.
- The screen says how many empty maps are needed when you do not have enough, instead of only "see chat". Nothing is created or taken in that case.

## 0.1.1
- Fix: dithering no longer tints the area after a saturated color the map palette cannot reach (error is now computed from clamped values).
- Fix: a broken `config/lumenmaps.json` is no longer overwritten with defaults; it stays as is and a copy is saved as `lumenmaps.json.broken`.
- Fix: leaving the server in the middle of an upload no longer throws on the title screen (the upload is dropped on disconnect).
- Only `https://` links are downloaded (plain `http://` is refused), and a download that drips bytes is cut after 45 seconds.
- A system without the file window (no java.desktop or no display) now shows a clear message instead of doing nothing; the window no longer blocks the preview worker.
- The screen no longer shows the "created" or "refused" line from the previous visit.
- Server: a dead player cannot receive maps; the hourly quota no longer grows without bound when the limit is off.

## 0.1.0
- First release: choose an image (file window, path, https link or drag and drop), size 1x1 to 5x5, fit / crop / stretch, dithering, preview in map colors.
- Client quantizes to the map palette and uploads in chunks; the server validates and delivers locked, numbered filled maps ("Image column,row").
- Server config `config/lumenmaps.json`: `enabled`, `maxMapsPerImage`, `maxMapsPerPlayerPerHour`, cost item, permission node with op-level fallback.
- English and Spanish (es_ar); server messages follow the player's game language. Network ids `lumenmaps:*_v2`.
