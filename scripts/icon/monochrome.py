#!/usr/bin/env python3
"""Makes the monochrome layer of the adaptive icon of HIDE para Android: the HIDE portrait as
three flat shapes, the hat, the head and the robe, with narrow gaps between them, for the icons
that Android 13+ tints in the colours of the wallpaper.

The shapes come from the portrait's colours, not from a drawing: the background is ochre on the
left and teal on the right, the hat and robe are navy, and what is left is the head (skin and
hair). The edges are traced into a vector drawable, so the layer stays sharp at any size.

    scripts/icon/monochrome.py ../hide-web/assets/hide-logo.png

Needs libvips (brew install vips) and nothing beyond Python's standard library. Writes
app/src/main/res/drawable/ic_launcher_monochrome.xml.
"""

import argparse
import subprocess
import tempfile
from collections import deque
from pathlib import Path

SIDE = 512  # the portrait is classified at this size
BLUR = 2.5  # pixels of blur before classifying, over the cracks of the paint
GAP = 14  # pixels between the shapes, about 1.5 dp in the icon, still seen at launcher size
FIGURE_DP = 56  # the figure's height in the 108 dp of the layer, inside the 66 dp safe zone
BRIM = 142  # no pixel of the hat lies below this row; the navy below it is the hair's shadow
CROWN = 8  # nor above this one: the darker edge of the painting would join the crown
BRIM_TOP = 96  # above this row the hat is its crown, whose top fades into that edge: its hull
EPSILON = 0.6  # pixels a traced edge may stray from the shape


def portrait_pixels(source: Path, work: Path) -> bytes:
    """The portrait at SIDE × SIDE, blurred, as 8-bit RGB rows."""
    ppm = work / "portrait.ppm"
    subprocess.run(["vips", "thumbnail", str(source), str(work / "small.v"), str(SIDE),
                    "--height", str(SIDE), "--size", "force"], check=True)
    subprocess.run(["vips", "gaussblur", str(work / "small.v"), str(work / "blur.v"), str(BLUR)],
                   check=True)
    subprocess.run(["vips", "copy", str(work / "blur.v"), str(ppm)], check=True)
    data = ppm.read_bytes()
    fields, i = [], 0
    while len(fields) < 4:
        while data[i:i + 1].isspace():
            i += 1
        if data[i:i + 1] == b"#":
            while data[i:i + 1] != b"\n":
                i += 1
            continue
        j = i
        while not data[j:j + 1].isspace():
            j += 1
        fields.append(data[i:j])
        i = j
    assert fields[0] == b"P6" and int(fields[1]) == SIDE and int(fields[2]) == SIDE
    return data[i + 1:]


BACKGROUND, NAVY, HEAD = 0, 1, 2


def classify(pixels: bytes) -> list[int]:
    classes = []
    for i in range(0, SIDE * SIDE * 3, 3):
        r, g, b = pixels[i], pixels[i + 1], pixels[i + 2]
        if g > r + 8 and b > r:
            classes.append(BACKGROUND)  # teal
        elif r > 150 and g >= 0.785 * r:
            classes.append(BACKGROUND)  # ochre
        elif b >= 0.9 * r and r + g + b < 200:
            classes.append(NAVY)
        else:
            classes.append(HEAD)
    return classes


def component(mask: list[bool], seed: tuple[int, int]) -> list[bool]:
    """The pixels of mask connected to seed."""
    x, y = seed
    assert mask[y * SIDE + x], f"{seed} is not in the shape"
    out = [False] * (SIDE * SIDE)
    out[y * SIDE + x] = True
    queue = deque([(x, y)])
    while queue:
        x, y = queue.popleft()
        for nx, ny in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
            if 0 <= nx < SIDE and 0 <= ny < SIDE:
                k = ny * SIDE + nx
                if mask[k] and not out[k]:
                    out[k] = True
                    queue.append((nx, ny))
    return out


def filled(mask: list[bool]) -> list[bool]:
    """The mask with its holes filled: what the outside cannot reach becomes part of it."""
    outside = [False] * (SIDE * SIDE)
    queue = deque()
    for t in range(SIDE):
        for x, y in ((t, 0), (t, SIDE - 1), (0, t), (SIDE - 1, t)):
            k = y * SIDE + x
            if not mask[k] and not outside[k]:
                outside[k] = True
                queue.append((x, y))
    while queue:
        x, y = queue.popleft()
        for nx, ny in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)):
            if 0 <= nx < SIDE and 0 <= ny < SIDE:
                k = ny * SIDE + nx
                if not mask[k] and not outside[k]:
                    outside[k] = True
                    queue.append((nx, ny))
    return [not o for o in outside]


def distance(mask: list[bool]) -> list[float]:
    """For each pixel, its distance to the nearest pixel of mask (chamfer 3-4, in pixels)."""
    far = 10 ** 9
    d = [0 if m else far for m in mask]
    for y in range(SIDE):
        for x in range(SIDE):
            k = y * SIDE + x
            best = d[k]
            if x > 0:
                best = min(best, d[k - 1] + 3)
            if y > 0:
                best = min(best, d[k - SIDE] + 3)
                if x > 0:
                    best = min(best, d[k - SIDE - 1] + 4)
                if x < SIDE - 1:
                    best = min(best, d[k - SIDE + 1] + 4)
            d[k] = best
    for y in range(SIDE - 1, -1, -1):
        for x in range(SIDE - 1, -1, -1):
            k = y * SIDE + x
            best = d[k]
            if x < SIDE - 1:
                best = min(best, d[k + 1] + 3)
            if y < SIDE - 1:
                best = min(best, d[k + SIDE] + 3)
                if x < SIDE - 1:
                    best = min(best, d[k + SIDE + 1] + 4)
                if x > 0:
                    best = min(best, d[k + SIDE - 1] + 4)
            d[k] = best
    return [v / 3 for v in d]


def opened(mask: list[bool], radius: float) -> list[bool]:
    """The mask without the parts narrower than 2 × radius: thin bridges and specks."""
    eroded = [v > radius for v in distance([not m for m in mask])]
    return [v <= radius for v in distance(eroded)]


def smoothed(mask: list[bool], radius: float, notches: float | None = None) -> list[bool]:
    """The mask with its notches (narrower than 2 × notches, by default radius) filled, then its
    teeth narrower than 2 × radius rounded off."""
    notches = radius if notches is None else notches
    dilated = [v <= notches for v in distance(mask)]
    closed = [v > notches for v in distance([not d for d in dilated])]
    return opened(closed, radius)


def hull(mask: list[bool]) -> list[bool]:
    """The convex hull of the mask (Andrew's monotone chain over the pixels' corners), filled."""
    corners = sorted({(x + dx, y + dy) for k, on in enumerate(mask) if on
                      for x, y in [(k % SIDE, k // SIDE)] for dx in (0, 1) for dy in (0, 1)})
    cross = lambda o, a, b: (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0])
    lower, upper = [], []
    for p in corners:
        while len(lower) >= 2 and cross(lower[-2], lower[-1], p) <= 0:
            lower.pop()
        lower.append(p)
    for p in reversed(corners):
        while len(upper) >= 2 and cross(upper[-2], upper[-1], p) <= 0:
            upper.pop()
        upper.append(p)
    polygon = lower[:-1] + upper[:-1]
    out = [False] * (SIDE * SIDE)
    for y in range(SIDE):
        cy = y + 0.5
        xs = sorted(x0 + (cy - y0) * (x1 - x0) / (y1 - y0)
                    for (x0, y0), (x1, y1) in zip(polygon, polygon[1:] + polygon[:1])
                    if (y0 <= cy < y1) or (y1 <= cy < y0))
        for a, b in zip(xs[0::2], xs[1::2]):
            for x in range(max(0, round(a)), min(SIDE, round(b))):
                out[y * SIDE + x] = True
    return out


def shapes(classes: list[int]) -> dict[str, list[bool]]:
    figure = [c != BACKGROUND for c in classes]
    figure = filled(component(opened(figure, 3), (SIDE // 2, SIDE // 2)))

    navy = [f and c == NAVY for f, c in zip(figure, classes)]
    hat = [n and CROWN <= k // SIDE < BRIM for k, n in enumerate(navy)]
    hat = filled(component(opened(hat, 2), (SIDE * 45 // 100, SIDE * 12 // 100)))
    crown = hull([on and k // SIDE < BRIM_TOP for k, on in enumerate(hat)])
    hat = smoothed([on or c for on, c in zip(hat, crown)], 6, 14)
    robe = [n and k // SIDE >= BRIM for k, n in enumerate(navy)]
    robe = smoothed(filled(component(opened(robe, 3), (SIDE * 60 // 100, SIDE * 94 // 100))), 8)

    near = distance([a or b for a, b in zip(hat, robe)])
    head = [f and not a and not b and v > GAP for f, a, b, v in zip(figure, hat, robe, near)]
    head = smoothed(filled(component(opened(head, 3), (SIDE * 40 // 100, SIDE * 50 // 100))), 3)
    return {"hat": hat, "head": head, "robe": robe}


def outline(mask: list[bool]) -> list[tuple[float, float]]:
    """The outer edge of a shape with no holes, as a closed polygon of pixel corners."""
    inside = lambda x, y: 0 <= x < SIDE and 0 <= y < SIDE and mask[y * SIDE + x]
    start = next((x, y) for y in range(SIDE) for x in range(SIDE) if inside(x, y))
    # Walk the edge from the top-left corner of the first pixel, with the shape on the right (y
    # grows downwards, so right of travelling +x is +y), one pixel side at a time.
    point, heading = start, (1, 0)
    points, first = [], None
    while True:
        x, y = point
        dx, dy = heading
        # The two pixels ahead of this corner, left and right of the line of travel.
        ahead_left = inside(x + (dx + dy) // 2, y + (dy - dx) // 2)
        ahead_right = inside(x + (dx - dy) // 2, y + (dy + dx) // 2)
        if ahead_left:
            step = (dy, -dx)  # the shape bends left
        elif ahead_right:
            step = heading
        else:
            step = (-dy, dx)  # the shape bends right
        if first is None:
            first = step
        elif point == start and step == first:
            return points
        points.append(point)
        point, heading = (x + step[0], y + step[1]), step


def simplified(points: list[tuple[float, float]]) -> list[tuple[float, float]]:
    """Ramer–Douglas–Peucker, on the polygon split at its two farthest-apart points."""

    def rdp(run):
        if len(run) < 3:
            return run
        (ax, ay), (bx, by) = run[0], run[-1]
        length = ((bx - ax) ** 2 + (by - ay) ** 2) ** 0.5 or 1
        far, index = 0.0, 0
        for i in range(1, len(run) - 1):
            px, py = run[i]
            d = abs((bx - ax) * (ay - py) - (ax - px) * (by - ay)) / length
            if d > far:
                far, index = d, i
        if far <= EPSILON:
            return [run[0], run[-1]]
        return rdp(run[:index + 1])[:-1] + rdp(run[index:])

    # Pixel corners make stairs: smooth them first by taking the midpoints of the edges.
    mids = [((x0 + x1) / 2, (y0 + y1) / 2)
            for (x0, y0), (x1, y1) in zip(points, points[1:] + points[:1])]
    half = len(mids) // 2
    return rdp(mids[:half + 1])[:-1] + rdp(mids[half:] + mids[:1])[:-1]


def path_data(polygon: list[tuple[float, float]], scale: float, left: float, top: float) -> str:
    coordinates = [f"{left + x * scale:.2f},{top + y * scale:.2f}" for x, y in polygon]
    return "M" + " ".join(coordinates[:1]) + "L" + " ".join(coordinates[1:]) + "Z"


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("portrait", type=Path, help="hide-web/assets/hide-logo.png")
    res = Path(__file__).resolve().parents[2] / "app/src/main/res"
    parser.add_argument("--res", type=Path, default=res, help="the app's res folder")
    arguments = parser.parse_args()

    with tempfile.TemporaryDirectory() as work:
        parts = shapes(classify(portrait_pixels(arguments.portrait, Path(work))))

    polygons = {name: simplified(outline(mask)) for name, mask in parts.items()}
    every = [p for polygon in polygons.values() for p in polygon]
    x0, x1 = min(x for x, _ in every), max(x for x, _ in every)
    y0, y1 = min(y for _, y in every), max(y for _, y in every)
    scale = FIGURE_DP / (y1 - y0)
    left = 54 - (x0 + x1) / 2 * scale
    top = 54 - (y0 + y1) / 2 * scale

    lines = [
        '<?xml version="1.0" encoding="utf-8"?>',
        "<!-- The monochrome layer of the app icon: the HIDE portrait as the hat, the head and the",
        "     robe. Generated by scripts/icon/monochrome.py from hide-web/assets/hide-logo.png: do",
        "     not edit by hand. The system tints it; only its shape counts. -->",
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
        '    android:width="108dp"',
        '    android:height="108dp"',
        '    android:viewportWidth="108"',
        '    android:viewportHeight="108">',
    ]
    for name, polygon in polygons.items():
        lines.append(f"    <!-- {name}, {len(polygon)} points -->")
        lines.append('    <path android:fillColor="#FF000000"')
        lines.append(f'        android:pathData="{path_data(polygon, scale, left, top)}" />')
    lines.append("</vector>\n")
    target = arguments.res / "drawable/ic_launcher_monochrome.xml"
    target.write_text("\n".join(lines))
    sizes = ", ".join(f"{name} {len(polygon)}" for name, polygon in polygons.items())
    print(f"{target}: points {sizes}; figure {(x1 - x0) * scale:.1f} × {FIGURE_DP} dp")


if __name__ == "__main__":
    main()
