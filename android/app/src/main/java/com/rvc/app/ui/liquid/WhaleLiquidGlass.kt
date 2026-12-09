/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app.ui.liquid

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

private const val LIQUID_SHADER = """
 uniform shader content;
 uniform float2 resolution;
 half4 main(float2 p) {
   float2 uv = p / resolution;
   float2 edge = min(uv, 1.0 - uv);
   float rim = 1.0 - smoothstep(0.0, 0.10, min(edge.x, edge.y));
   float2 refracted = p + (uv - 0.5) * (2.0 * rim);
   half4 c = content.eval(refracted);
   return half4(c.rgb + half3(0.16 * rim), max(c.a, half(0.18)));
 }
"""

/** API 33+ AGSL lens effect; API 29–32 keeps a soft translucent/highlight fallback. */
@Composable
fun Modifier.whaleLiquidLens(): Modifier {
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) runCatching { RuntimeShader(LIQUID_SHADER) }.getOrNull() else null }
    return if (Build.VERSION.SDK_INT >= 33 && shader != null) {
        graphicsLayer {
            shader.setFloatUniform("resolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
            renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }
    } else {
        background(Brush.verticalGradient(listOf(Color.White.copy(alpha=.24f), Color.White.copy(alpha=.07f), Color.Transparent)))
    }
}
