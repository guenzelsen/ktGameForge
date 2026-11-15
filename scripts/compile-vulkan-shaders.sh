#!/usr/bin/env bash
set -euo pipefail

repository_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
shader_dir="$repository_root/src/main/resources/shaders/vulkan"

command -v glslc >/dev/null || { echo 'glslc is required to rebuild Vulkan shaders' >&2; exit 1; }
for source in scene.vert scene.frag shadow.vert skybox.vert skybox.frag outline.vert outline.frag imgui.vert imgui.frag; do
    glslc -O "$shader_dir/$source" -o "$shader_dir/$source.spv"
done
