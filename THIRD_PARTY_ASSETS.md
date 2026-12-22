# Third-party asset notice

The anime avatar shown on the Monika home screen is **derived artwork** from
third-party 3D models. Please read this before publishing the repository.

## What is in this repository

| Path | Status | Notes |
| --- | --- | --- |
| `app/src/main/res/drawable-nodpi/monika_*.png` | **tracked** | Full-body rendered frames derived from the models below |
| `mmd_models/` | **ignored** | The original PMX files and textures, never committed |
| `tools/` | tracked | The parser / rasteriser / asset scripts used to render the PNGs |

## Where the artwork comes from

The full-body frames in `app/src/main/res/drawable-nodpi/` were rendered
offline from the PMX model `1745385427487/薇薇安.pmx`, which came from the
`1745385427487.zip` archive found on the SD card. Every archive shipped a
`使用规则.txt` (usage rules) file. Translated, they state:

* **Do not redistribute** the model or any resource derived from someone
  else's model (`请勿二次配布`).
* **Do not use commercially** (`请勿用于商业用途`).
* Do not use for R18, violent/gory, political, personal-attack or extreme
  religious content.
* Respect the original creator and credit them.
* The copyright stays with the original publisher (NetEase / 深空之眼), not
  with the person who extracted or repaired the file.

## What this means for you

1. **Keep this repository private.** The PNGs are a derivative of a protected
   model, so pushing them to a public repository is redistribution.
2. **Do not sell anything that ships this app.**
3. **Credit the original creators** if you share builds of the app.
4. If you need a redistributable build, replace the character frames with your
   own artwork — `app/src/main/java/com/monika/assistant/ui/MonikaAvatar.kt` only
   references `R.drawable.monika_*`, so swapping the files is enough.

## Regenerating the artwork

The models are not in git. Extract the archives into `mmd_models/` and run:

```bash
pip install pillow numpy
python3 tools/render_realistic.py
```

`tools/render_models.py` and `tools/render_faces.py` can render the other
characters if you would rather pick a different one.
