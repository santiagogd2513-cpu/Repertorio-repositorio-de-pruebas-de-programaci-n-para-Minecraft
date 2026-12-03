"""Generate the original model, textures and sound mix for Orbital Dawn."""
import copy
import json
import subprocess
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/modbase"
RNG = np.random.default_rng(4745)


def texture_and_model():
    size = 128
    colors = [(52, 56, 62), (112, 121, 131), (20, 26, 33), (7, 44, 54),
              (28, 123, 143), (30, 31, 34), (169, 117, 52), (15, 21, 29)]
    texture = Image.new("RGB", (size, size))
    for i, color in enumerate(colors):
        grain = RNG.normal(0, 2.4, (32, 32, 1))
        stripes = RNG.normal(0, 1.2, (32, 1, 1))
        pixels = np.clip(np.asarray(color) + grain + stripes, 0, 255).astype("uint8")
        texture.paste(Image.fromarray(pixels), ((i % 4) * 32, (i // 4) * 32))

    draw = ImageDraw.Draw(texture)
    for x, y in [(6, 7), (18, 11), (26, 26)]:
        draw.line((x, y, x + 4, y - 1), fill=(83, 87, 89))
    for x in range(100, 126, 4):
        for y in range(6, 28, 4):
            draw.point((x, y), fill=(41, 93, 97))
    draw.rounded_rectangle((100, 6, 124, 24), radius=2, outline=(69, 176, 178))
    draw.ellipse((109, 11, 115, 17), outline=(127, 245, 225))
    draw.line((106, 14, 118, 14), fill=(76, 188, 162))
    draw.line((112, 9, 112, 19), fill=(76, 188, 162))
    for x in range(34, 61, 5):
        draw.line((x, 36, x, 59), fill=(81, 85, 91))
    texture.save(ASSETS / "textures/item/orbital_controller.png", optimize=True)

    def uv(tile):
        x, y = 4 * (tile % 4), 4 * (tile // 4)
        return [x + .125, y + .125, x + 3.875, y + 3.875]

    elements = []

    def cuboid(start, end, material, **surfaces):
        faces = {face: {"uv": uv(surfaces.get(face, material)), "texture": "#controller"}
                 for face in ("up", "down", "north", "south", "east", "west")}
        elements.append({"from": start, "to": end, "faces": faces})

    cuboid([4, 5.6, 1.5], [12, 10, 14.5], 0, down=2, north=7, south=2)
    cuboid([3.65, 6.2, 2], [4.15, 10.3, 14], 1)
    cuboid([11.85, 6.2, 2], [12.35, 10.3, 14], 1)
    cuboid([4.35, 10, 2.05], [11.65, 10.25, 8.5], 2)
    cuboid([4.75, 10.25, 2.45], [11.25, 10.38, 8.10], 3)
    cuboid([6.25, 10, 9.4], [9.75, 10.37, 12.9], 1, up=2)
    cuboid([6.55, 10.37, 9.7], [9.45, 10.83, 12.6], 4)
    cuboid([5.1, 6.65, 13.95], [10.9, 8.15, 14.7], 5)
    cuboid([6.7, 7, 14.6], [9.3, 7.8, 14.83], 7)
    cuboid([4.15, 8.4, .83], [6.4, 9.45, 2.0], 2)
    cuboid([4.35, 8.55, .28], [5.1, 9.3, .95], 1)
    cuboid([5.62, 8.55, .28], [6.37, 9.3, .95], 1)
    for x in (4.55, 11.12):
        for z in (2.05, 13.58):
            cuboid([x, 10, z], [x + .34, 10.15, z + .34], 1)
    for z in (9.55, 10.4, 11.25):
        cuboid([10.78, 10, z], [11.3, 10.13, z + .26], 6)
    for x in (4.1, 11.45):
        cuboid([x, 5.35, 5.8], [x + .46, 6.3, 13.9], 5)

    model = {
        "parent": "minecraft:block/block", "texture_size": [128, 128],
        "textures": {"controller": "modbase:item/orbital_controller", "particle": "modbase:item/orbital_controller"},
        "gui_light": "side", "elements": elements,
        "display": {
            "gui": {"rotation": [27, 35, 25], "scale": [.95, .95, .95]},
            "firstperson_righthand": {"rotation": [17, 6, -15], "translation": [1.5, 3, 1], "scale": [.92, .92, .92]},
            "thirdperson_righthand": {"rotation": [65, 0, 5], "translation": [0, 2, 1], "scale": [.68, .68, .68]},
            "ground": {"translation": [0, 3, 0], "scale": [.55, .55, .55]},
            "fixed": {"rotation": [90, 0, 0]}
        }
    }
    pressed = copy.deepcopy(model)
    pressed["elements"][6]["to"][1] = 10.53
    pressed["elements"][6]["faces"]["up"]["uv"] = uv(6)
    model["overrides"] = [{"predicate": {"modbase:locked": 1}, "model": "modbase:item/orbital_controller_pressed"}]
    for name, data in (("orbital_controller", model), ("orbital_controller_pressed", pressed)):
        (ASSETS / f"models/item/{name}.json").write_text(json.dumps(data, separators=(",", ":")) + "\n")


def planet():
    size = 448
    axis = (np.arange(size) - (size - 1) / 2) / (size * .426)
    x, y = np.meshgrid(axis, -axis)
    radius = np.hypot(x, y)
    z = np.sqrt(np.clip(1 - radius ** 2, 0, 1))
    longitude = np.arctan2(x, z) + .25
    latitude = np.arcsin(np.clip(y, -.9999, .9999))

    def coasts(frequency):
        return (np.sin(frequency * longitude + 1.3 * np.sin(latitude * 9))
                + .65 * np.sin(frequency * 1.25 * latitude - 1.7 * np.sin(longitude * 5))
                + .27 * np.sin(frequency * 2.3 * (longitude + latitude)))

    land = coasts(4.8) + .36 * coasts(13) + .16 * coasts(32)
    height = np.clip(land - .29, 0, 1.3)
    landmask = np.clip((land - .24) * 23, 0, 1)
    dry = np.clip(np.cos(3.1 * latitude + .8 * np.sin(longitude * 9)) - height * .6, 0, 1)
    sea = np.stack([np.full_like(x, .038), .13 + .08 * (1 - z), .24 + .16 * (1 - z)], axis=-1)
    ground = np.stack([.14 + .27 * dry + .11 * height,
                       .23 + .15 * dry + .10 * height, .13 + .10 * dry + .16 * height], axis=-1)
    surface = sea * (1 - landmask[..., None]) + ground * landmask[..., None]

    clouds = np.zeros_like(x)
    for grid, weight in ((9, .50), (17, .31), (33, .21), (65, .12), (129, .07)):
        raw = Image.fromarray(RNG.integers(0, 255, (grid, grid), dtype="uint8"))
        layer = np.asarray(raw.resize((size, size), Image.Resampling.BICUBIC)) / 255
        warp = (np.sin(np.arange(size)[:, None] * (.016 + grid * .00013)) * (size * .16)).astype(int)
        columns = (np.arange(size)[None, :] + warp) % size
        layer = np.take_along_axis(layer, columns, axis=1)
        clouds += weight * layer
    bands = .13 * np.sin(latitude * 23 + 2.5 * np.sin(longitude * 4))
    opaque = np.clip((clouds + bands - .61) * 2.5, 0, .85)
    surface = surface * (1 - opaque[..., None]) + opaque[..., None] * [.79, .85, .92]

    diffuse = np.maximum(0, x * -.72 + y * .61 + z * .34)
    lit = np.minimum(1, diffuse * .94 + .095)
    edge = np.maximum(0, 1 - z) ** 3 * (.09 + .48 * diffuse)
    surface = surface * lit[..., None] + edge[..., None] * [.20, .52, .87]
    limb = np.exp(-np.maximum(0, radius - 1) * 57) * np.clip((1.12 - radius) * 10, 0, 1)
    atmosphere = (radius > 1) & (radius < 1.12)
    surface[atmosphere] = [.11, .39, .75]
    alpha = np.where(radius <= 1, np.clip((1.006 - radius) * 187, 0, 1),
                     limb * (.17 + .83 * np.clip(y - .30 * x, 0, 1)))
    im = Image.fromarray(np.clip(np.dstack([surface, alpha]) * 255, 0, 255).astype("uint8"))
    im = im.quantize(96, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE)
    im.save(ASSETS / "textures/gui/planet.png", optimize=True)


def soundtrack():
    rate = 44100
    time = np.arange(rate * 30) / rate
    channels = np.zeros((time.size, 2), dtype=np.float32)

    def smooth_at(x, edge=.06):
        v = np.clip(x / edge, 0, 1)
        return v * v * (3 - 2 * v)

    def fade(start, end, ramp=.2):
        return smooth_at(time - start, ramp) * smooth_at(end - time, ramp)

    pink = np.interp(np.arange(time.size), np.arange(0, time.size, 68),
                     RNG.normal(0, 1, len(np.arange(0, time.size, 68))))
    sand = RNG.normal(0, 1, time.size)
    wind = np.interp(np.arange(time.size), np.arange(0, time.size, 380),
                     RNG.normal(0, 1, len(np.arange(0, time.size, 380))))

    def add(signal, pan=0.0):
        channels[:, 0] += signal * np.sqrt((1 - pan) * .5)
        channels[:, 1] += signal * np.sqrt((1 + pan) * .5)

    def ring(at, frequency, decay, gain, pan=0.0):
        t = time - at
        tone = np.sin(2 * np.pi * frequency * t) + .19 * np.sin(2 * np.pi * frequency * 2.68 * t)
        add(tone * np.exp(-np.maximum(0, t) / decay) * smooth_at(t, .008) * gain, pan)

    ground = fade(0, 5, .20) + .76 * fade(17, 21.55, .26) + .8 * fade(24.3, 30, .6)
    ripple = (.66 + .19 * np.sin(2 * np.pi * time * .38) + .15 * np.sin(2 * np.pi * time * .83))
    add((wind * .024 + sand * .003) * ground * (.65 + .35 * ripple), -.25)
    add((pink * .014 + sand * .007) * ground * ripple, .27)

    ring(.018, 134, .023, .14)
    ring(.10, 520, .12, .092, -.10)
    ring(.23, 784, .18, .083, .10)
    bed = fade(5, 16.5, .65)
    add((np.sin(2 * np.pi * (51 * time + .16 * np.sin(time * 3))) * .054 + wind * .009) * bed)
    add(np.sin(2 * np.pi * 152.3 * time) * bed * .016, -.43)
    align = np.clip((time - 10) / 5.8, 0, 1)
    for i, (freq, pan) in enumerate(((170, -.62), (229, .53), (318, .07))):
        shift = np.maximum(time - 10, 0)
        gliss = freq * shift + (220 - freq) * np.minimum(shift, 5.8) ** 2 / 11.6
        gliss += np.maximum(0, shift - 5.8) * (220 - freq)
        add(np.sin(2 * np.pi * gliss + i * .71) * fade(10 + i * .22, 16.44, .35)
            * (.018 + .015 * align), pan)
    ring(15.97, 451, .055, .08, -.15)
    ring(16.0, 127, .094, .11, .15)
    for i, f in enumerate((110.0, 164.8, 246.94)):
        add(np.sin(2 * np.pi * f * time + .21 * np.sin(time * (.9 + i))) *
            fade(6.7 + .4 * i, 15.3 + i * .2, 1.3) * .014, -.30 + i * .30)

    pulse = np.maximum(time - 22.0, 0)
    add((sand * .11 + np.sin(2 * np.pi * (970 * pulse - 360 * pulse ** 2)) * .12)
        * smooth_at(time - 22, .002) * np.exp(-pulse * 23), .06)
    for delay, gain, pan in ((.22, .59, 0), (.61, .20, -.66), (.95, .13, .71), (1.31, .072, -.40)):
        local = np.maximum(time - 22 - delay, 0)
        envelope = smooth_at(time - 22 - delay, .035) * np.exp(-local * 3.8)
        bass = np.sin(2 * np.pi * (54 * local + 3.2 * np.log1p(25 * local)))
        mid = np.sin(2 * np.pi * (175 * local - 15 * local ** 2))
        add(envelope * gain * (.49 * bass + .24 * mid + .19 * wind + .11 * pink + .09 * sand), pan)

    for i in range(22):
        at = 23.22 + RNG.random() * 4.2
        ring(at, 350 + RNG.random() * 1200, .014 + RNG.random() * .027,
             .014 + RNG.random() * .019, RNG.uniform(-.6, .6))
    ring(29.35, 294, .20, .074)
    out = ASSETS / "sounds/orbital_dawn.ogg"
    pcm = (np.clip(channels * 1.22, -1, 1) * 32767).astype("<i2")
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "s16le", "-ar", str(rate), "-ac", "2",
                    "-i", "pipe:0", "-c:a", "libvorbis", "-q:a", "3", str(out)],
                   input=pcm.tobytes(), check=True)


if __name__ == "__main__":
    texture_and_model()
    planet()
    soundtrack()
