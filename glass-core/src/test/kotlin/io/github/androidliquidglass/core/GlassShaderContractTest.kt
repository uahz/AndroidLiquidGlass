package io.github.androidliquidglass.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassShaderContractTest {

    private fun shaderFile(): File {
        val candidates = listOf(
            File("src/main/assets/${GlassShaderContract.SHADER_ASSET_PATH}"),
            File("glass-core/src/main/assets/${GlassShaderContract.SHADER_ASSET_PATH}"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Cannot find ${GlassShaderContract.SHADER_ASSET_PATH} from ${File(".").absolutePath}")
    }

    @Test
    fun agslUniformsMatchKotlinContractExactly() {
        val source = shaderFile().readText()
        val scalarOrVector = Regex("""uniform\s+(float|float2|float4)\s+(\w+)""")
        val declared = mutableMapOf<String, Int>()
        for (match in scalarOrVector.findAll(source)) {
            val arity = when (match.groupValues[1]) {
                "float" -> 1
                "float2" -> 2
                else -> 4
            }
            declared[match.groupValues[2]] = arity
        }
        assertEquals(GlassShaderContract.floatUniformArities, declared)

        val shaderUniforms = Regex("""uniform\s+shader\s+(\w+)""").findAll(source)
            .map { it.groupValues[1] }
            .toList()
        assertEquals(listOf(GlassShaderContract.INPUT_SHADER_NAME), shaderUniforms)
    }

    @Test
    fun shaderSamplesLiveBackdropAndUsesValidSmoothstepBounds() {
        val source = shaderFile().readText()
        assertTrue(source.contains("backdrop.eval("))
        assertTrue(source.contains("half4 main(float2 fragCoord)"))

        val smoothstep = Regex("""smoothstep\(\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)\s*,""")
        val matches = smoothstep.findAll(source).toList()
        assertTrue("Expected smoothstep calls in shader", matches.isNotEmpty())
        for (m in matches) {
            val edge0 = m.groupValues[1].toFloat()
            val edge1 = m.groupValues[2].toFloat()
            assertTrue("smoothstep edge0 ($edge0) must be < edge1 ($edge1)", edge0 < edge1)
        }
    }

    @Test
    fun shaderAppliesPremultipliedAlphaOnReturn() {
        val source = shaderFile().readText()
        assertTrue(source.contains("lit.x * a"))
        assertTrue(source.contains("shadowPre * (1.0 - a)"))
    }

    @Test
    fun shaderUsesAgslFloatLiteralsWithoutCppSuffix() {
        // AGSL's RuntimeShader compiler rejects `0.12f` ("expected ';', but found 'f'").
        val withoutComments = shaderFile().readText()
            .lineSequence()
            .map { it.substringBefore("//") }
            .joinToString("\n")
        val cppSuffix = Regex("""\d+\.\d+[fF]\b""")
        assertTrue(
            "AGSL forbids 'f' suffix on float literals: ${cppSuffix.findAll(withoutComments).map { it.value }.toList()}",
            cppSuffix.findAll(withoutComments).none(),
        )
    }
}
