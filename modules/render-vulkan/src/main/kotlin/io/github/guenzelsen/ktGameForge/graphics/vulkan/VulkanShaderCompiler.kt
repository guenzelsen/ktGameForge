package io.github.guenzelsen.ktGameForge.graphics.vulkan

import org.lwjgl.system.MemoryUtil
import org.lwjgl.util.shaderc.Shaderc
import java.nio.ByteBuffer

/** Compiles GLSL to SPIR-V at runtime with shaderc, for shader reload without an installed compiler. */
internal object VulkanShaderCompiler {
    private const val ENTRY_POINT = "main"

    /** Shader stages the scene pipeline reloads. */
    enum class Stage(
        val kind: Int,
    ) {
        VERTEX(Shaderc.shaderc_glsl_vertex_shader),
        FRAGMENT(Shaderc.shaderc_glsl_fragment_shader),
    }

    /**
     * Returns a direct buffer holding SPIR-V for [source].
     *
     * @throws IllegalArgumentException with shaderc's diagnostics when compilation fails.
     */
    fun compile(
        source: String,
        stage: Stage,
        name: String,
    ): ByteBuffer {
        val compiler = Shaderc.shaderc_compiler_initialize()
        check(compiler != MemoryUtil.NULL) { "Could not initialize the shaderc compiler." }
        val options = Shaderc.shaderc_compile_options_initialize()
        try {
            Shaderc.shaderc_compile_options_set_optimization_level(options, Shaderc.shaderc_optimization_level_performance)
            val result = Shaderc.shaderc_compile_into_spv(compiler, source, stage.kind, name, ENTRY_POINT, options)
            check(result != MemoryUtil.NULL) { "shaderc returned no result for $name." }
            try {
                require(Shaderc.shaderc_result_get_compilation_status(result) == Shaderc.shaderc_compilation_status_success) {
                    "$name: ${Shaderc.shaderc_result_get_error_message(result)?.trim()}"
                }
                val bytes = checkNotNull(Shaderc.shaderc_result_get_bytes(result)) { "shaderc produced no SPIR-V for $name." }
                return ByteBuffer.allocateDirect(bytes.remaining()).put(bytes).flip()
            } finally {
                Shaderc.shaderc_result_release(result)
            }
        } finally {
            Shaderc.shaderc_compile_options_release(options)
            Shaderc.shaderc_compiler_release(compiler)
        }
    }
}
