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
    size = 576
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
    im.save(ASSETS / "textures/gui/planet.png", optimize=True)
    cloud_light = (.22 + .78 * diffuse)[..., None] * np.array([.87, .93, 1.0])
    cloud_alpha = opaque * np.clip((.985 - radius) * 45, 0, 1)
    cloud_img = Image.fromarray(np.clip(np.dstack([cloud_light, cloud_alpha]) * 255, 0, 255).astype("uint8"))
    cloud_img.save(ASSETS / "textures/gui/orbital_clouds.png", optimize=True)


def soundtrack():
    rate = 32000
    duration = 180
    shots = [0.65, 10, 23, 40, 56, 74, 91, 106, 120, 165]
    chords = [(55.0, 82.41, 130.81), (46.25, 69.30, 110.0),
              (49.0, 73.42, 116.54), (41.20, 61.74, 98.0)]
    out = ASSETS / "sounds/orbital_dawn.ogg"
    command = ["ffmpeg", "-y", "-v", "error", "-f", "s16le", "-ar", str(rate), "-ac", "2",
               "-i", "pipe:0", "-c:a", "libvorbis", "-q:a", "-1", str(out)]
    with subprocess.Popen(command, stdin=subprocess.PIPE) as encoder:
        for start in range(0, duration, 5):
            time = start + np.arange(rate * 5, dtype=np.float64) / rate
            stereo = np.zeros((time.size, 2), dtype=np.float64)

            def ramp(a, b):
                t = np.clip((time - a) / (b - a), 0, 1)
                return t * t * (3 - 2 * t)

            def window(a, b, attack, release):
                return ramp(a, a + attack) * (1 - ramp(b - release, b))

            def tone(frequency, phase=0):
                return np.sin(2 * np.pi * frequency * time + phase)

            def add(signal, pan=0):
                stereo[:, 0] += signal * np.sqrt((1 - pan) * 0.5)
                stereo[:, 1] += signal * np.sqrt((1 + pan) * 0.5)

            def note(at, frequency, decay, gain, pan=0):
                if at < start - 7 * decay or at > start + 5:
                    return
                tau = np.maximum(0, time - at)
                ring = np.sin(2 * np.pi * (frequency * tau + .28 * np.sin(67 * tau)))
                ring += .14 * np.sin(2 * np.pi * frequency * 2.31 * tau)
                add(ring * ramp(at, at + 0.011) * np.exp(-tau / decay) * gain, pan)

            atmo = np.sum([tone(f, phase) for f, phase in
                           [(24.3, .2), (44.7, 1.4), (69.7, .5), (94.9, 2.6),
                            (144.1, .7), (249.2, .9), (355.9, .2), (458.7, 2.1)]], axis=0) / 8
            note(.025, 206, .055, .16)
            note(.16, 587, .19, .13, -.16)

            for i, at in enumerate(shots):
                end = shots[i + 1] if i + 1 < len(shots) else duration
                if end < start or at > start + 5:
                    continue
                enter = window(at, end, .30, 1.10)
                if at < 120:
                    motor = tone(46.8 + i * 2.9, .40 * tone(.21 + i * .027))
                    motor += .25 * tone(161 + i * 8, .55 * tone(.9 + .07 * i))
                    gain = .080 if i in (0, 1, 4, 6, 7) else .025
                    add(enter * (motor * gain + atmo * .020), (-1) ** i * .54)
                    for part in range(4):
                        note(at + .35 + part * .43, 252 + i * 49 + part * 27, .21,
                             .040 / (1 + .25 * part), (-1) ** part * .51)

            for i, at in enumerate(range(5, 165, 10)):
                end = at + 15
                if end < start or at > start + 5:
                    continue
                envelope = window(at, end, 2.0, 4.8)
                for voice, frequency in enumerate(chords[i % len(chords)]):
                    detune = .40 * tone(.017 * (voice + 1), i)
                    add(tone(frequency, detune) * envelope * (.033 - voice * .004), (voice - 1) * .54)
                for beat in (0, 1.35, 4.10, 6.8):
                    note(at + beat, chords[i % len(chords)][2] * 2, .61, .020, .30)

            for i, at in enumerate((120, 129, 137.5, 148.5, 155)):
                end = at + 11
                whoosh = window(at, end, 1.85, 2.5)
                motion = tone(84 + i * 6, 1.07 * tone(.58 + i * .08))
                add(whoosh * (.041 * motion + .065 * atmo), (i % 3 - 1) * .48)
            note(120.02, 342, .66, .11, .32)
            if start >= 145:
                rng = np.random.default_rng(890 + start)
                indices = np.arange(time.size)
                grit = rng.normal(0, 1, time.size)
                bands = np.arange(0, time.size, 42)
                wind = np.interp(indices, bands, rng.normal(0, .66, len(bands)))
                block_edge = window(start, start + 5, .006, .006)
                reentry = window(148, 167.5, 7, .22)
                flutter = .63 + .37 * tone(3.8, .48 * tone(.37))
                add(reentry * block_edge * (.052 * grit + .091 * wind) * flutter, -.22)
                add(window(157, 167.43, 4, .45) * (atmo * .084 + tone(73, .9 * tone(2.3)) * .062))
                tau = np.maximum(0, time - 167.5)
                shock = ramp(167.5, 167.522) * np.exp(-tau * 3.4)
                sweep = np.sin(2 * np.pi * (49 * tau + 2.9 * np.log1p(39 * tau)))
                add(shock * (.47 * sweep + .26 * wind + .16 * grit) * block_edge)
                after = ramp(167.64, 167.95) * np.exp(-np.maximum(0, time - 167.64) * .53)
                add(after * (.15 * wind + .053 * grit + .099 * atmo) * block_edge, .19)
            for delay, decay, gain, pan in ((0, 1.2, .24, 0), (.39, 1.05, .13, -.59),
                                           (.82, 1.6, .10, .62), (1.42, 1.10, .063, -.38)):
                note(167.5 + delay, 58, decay, gain, pan)
                note(167.5 + delay, 154, decay * .58, gain * .45, pan)
            for i in range(31):
                note(168.27 + .22 * i, 228 + i % 5 * 173, .070 + (i % 3) * .041,
                     .052 * (1 - i / 38), (i % 3 - 1) * .51)
            note(179.25, 294, .16, .093)
            stereo *= (1 - ramp(179.72, 180))[:, None]
            encoder.stdin.write((np.clip(stereo, -1, 1) * 32767).astype("<i2").tobytes())
        encoder.stdin.close()
        if encoder.wait():
            raise RuntimeError("FFmpeg could not encode the soundtrack")


if __name__ == "__main__":
    texture_and_model()
    planet()
    soundtrack()
