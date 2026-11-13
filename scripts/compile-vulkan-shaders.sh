#!/usr/bin/env bash
set -euo pipefail

repository_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
shader_dir="$repository_root/src/main/resources/shaders/vulkan"

command -v glslc >/dev/null || { echo 'glslc is required to rebuild Vulkan shaders' >&2; exit 1; }
glslc -O "$shader_dir/prototype.vert" -o "$shader_dir/prototype.vert.spv"
glslc -O "$shader_dir/prototype.frag" -o "$shader_dir/prototype.frag.spv"
glslc -O "$shader_dir/prototype-procedural.vert" -o "$shader_dir/prototype-procedural.vert.spv"
glslc -O "$shader_dir/prototype-checker.frag" -o "$shader_dir/prototype-checker.frag.spv"
glslc -O "$shader_dir/imgui.vert" -o "$shader_dir/imgui.vert.spv"
glslc -O "$shader_dir/imgui.frag" -o "$shader_dir/imgui.frag.spv"
