# Changelog

## 0.1.0
- First release: choose an image (file window, path, https link or drag and drop), size 1x1 to 5x5, fit / crop / stretch, dithering, preview in map colors.
- Client quantizes to the map palette and uploads in chunks; the server validates and delivers locked, numbered filled maps ("Image column,row").
- Server config `config/lumenmaps.json`: `enabled`, `maxMapsPerImage`, `maxMapsPerPlayerPerHour`, cost item, permission node with op-level fallback.
- English and Spanish (es_ar); server messages follow the player's game language. Network ids `lumenmaps:*_v2`.
