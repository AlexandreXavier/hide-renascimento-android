#!/bin/sh
# Makes the background layer of the adaptive icon of HIDE para Android from the HIDE portrait
# (issue #1: «Ícone adaptativo com o retrato do logótipo como camada de fundo»).
#
# The launcher shows at most the middle 72 dp of the 108 dp of an adaptive icon, cut by its mask.
# The whole portrait goes in those 72 dp, as it fills the icon of HIDE para iPhone e iPad; the
# 18 dp around it, which only show while the launcher moves the icon, continue its colours as a
# blurred mirror, so no second hat or face appears at the edges.
#
#   scripts/icon/make.sh ../hide-web/assets/hide-logo.png
#
# Needs libvips (brew install vips). Writes app/src/main/res/mipmap-*/ic_launcher_background.webp.
set -eu

source=${1:?the HIDE portrait, hide-web/assets/hide-logo.png}
res=$(dirname "$0")/../../app/src/main/res
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# density, pixels per dp × 4
for density in mdpi:4 hdpi:6 xhdpi:8 xxhdpi:12 xxxhdpi:16; do
    name=${density%:*}
    quarter=${density#*:}
    visible=$((72 * quarter / 4))
    layer=$((108 * quarter / 4))
    margin=$(((layer - visible) / 2))
    vips thumbnail "$source" "$work/portrait.v" "$visible" --height "$visible" --size force
    vips embed "$work/portrait.v" "$work/mirror.v" "$margin" "$margin" "$layer" "$layer" --extend mirror
    vips gaussblur "$work/mirror.v" "$work/blurred.v" "$((margin / 2))"
    vips insert "$work/blurred.v" "$work/portrait.v" "$work/layer.v" "$margin" "$margin"
    mkdir -p "$res/mipmap-$name"
    vips copy "$work/layer.v" "$res/mipmap-$name/ic_launcher_background.webp[Q=90,strip]"
done
