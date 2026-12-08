package com.tlrecord.app.ui.glass

/** The licence of the code the liquid glass shader below is ported from. Shown in Settings › About. */
const val LIQUID_GLASS_LICENSE = """liquid-glass — https://github.com/bilalgursen/liquid-glass

MIT License

Copyright (c) 2026 Bilal Abdullah Gürşen

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the "Software"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE."""

/**
 * Liquid glass as an AGSL shader for a RenderEffect (Android 13+).
 *
 * The optics are a port of the WebGL2 fragment shader of liquid-glass by Bilal Abdullah Gürşen
 * (MIT, https://github.com/bilalgursen/liquid-glass): the same height field, refraction with
 * colour split, frost, top reflection, inner shading, studio rim light, fresnel, caustic, press
 * glow, pointer light and drop shadow, with the same constants. What a phone does not need is left
 * out (droplets, melting into neighbours, mirrored surroundings). WebGL reads blurred mip levels of
 * the page; AGSL has none, so the same softening is gathered from a few taps instead.
 *
 * Lengths are in the original's design units (a glass 120 units tall at rest), so every constant
 * carries over as is: uUnit says how many px one unit is.
 */
internal const val LIQUID_GLASS_SHADER = """
// Ported from liquid-glass (c) 2026 Bilal Abdullah Gürşen, MIT licence:
// https://github.com/bilalgursen/liquid-glass
uniform shader content;

uniform float2 uSize;      // this layer, px
uniform float2 uCenter;    // the glass's middle in this layer, px
uniform float uUnit;       // px per design unit
uniform float2 uHalf;      // half size, design units
uniform float uRadius;     // corner radius, design units
uniform float uBevel;
uniform float uTextured;   // 1 = clear glass that bends what lies behind it, 0 = tinted glass
uniform float4 uOptics;    // refract, magnify, dispersion, saturation
uniform float2 uBlur;      // softness of clear glass in its middle and at its rim (mip levels)
uniform float4 uColor;     // tint colour, and how much of it covers clear glass
uniform float uEdgeClear;  // tinted glass: how much it thins towards the rim
uniform float3 uSurface;   // what shows where nothing was drawn
uniform float4 uLook;      // rim light, caustic, inner shading, top reflection
uniform float2 uLook2;     // top reflection's base, fresnel
uniform float3 uShadow;    // amount, softness, offset (design units)
uniform float4 uGlow;      // press glow: centre (from the middle, design units), radius, amount
uniform float4 uLight;     // pointer light: centre, radius, whiteness

float roundRect(float2 p, float2 b, float r) {
  float2 q = abs(p) - b + r;
  return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float shape(float2 p) {
  return roundRect(p, uHalf, uRadius);
}

// The reference darkens linear colour; on sRGB values the same factor is k^(1/2.2).
float dim(float k) {
  return pow(clamp(k, 0.0, 1.0), 1.0 / 2.2);
}

float3 dim3(float3 k) {
  return pow(clamp(k, 0.0, 1.0), float3(1.0 / 2.2));
}

float height(float2 p) {
  float t = pow(clamp(-shape(p) / uBevel, 0.0, 1.0), 1.0 / 1.4);
  return sqrt(1.0 - (1.0 - t) * (1.0 - t));
}

float3 pick(float2 px) {
  float4 c = float4(content.eval(clamp(px, float2(0.5), uSize - 0.5)));
  return c.rgb + (1.0 - c.a) * uSurface;
}

// What lies behind at p (design units from the middle), as soft as a mip level lod of it:
// taps on a golden-angle spiral, as wide as that level's texels (six for a slight softening,
// twelve for a wider one).
float3 backdrop(float2 p, float lod) {
  float2 px = uCenter + p * uUnit;
  if (lod < 0.4) {
    return pick(px);
  }
  float r = 0.56 * exp2(lod);
  float3 sum = float3(0.0);
  if (r < 3.0) {
    for (int i = 0; i < 6; i++) {
      float f = float(i) + 0.5;
      float a = f * 2.39996323;
      sum += pick(px + sqrt(f / 6.0) * r * float2(cos(a), sin(a)));
    }
    return sum / 6.0;
  }
  for (int i = 0; i < 12; i++) {
    float f = float(i) + 0.5;
    float a = f * 2.39996323;
    sum += pick(px + sqrt(f / 12.0) * r * float2(cos(a), sin(a)));
  }
  return sum / 12.0;
}

half4 main(float2 fragCoord) {
  float2 local = (fragCoord - uCenter) / uUnit;
  float dist = shape(local);
  float ny = local.y / uHalf.y;
  float nx = local.x / uHalf.x;
  float devicePx = 1.0 / uUnit;

  // Drop shadow: tight and ambient, kept near the glass, faded before the layer's edge.
  float vFade = smoothstep(-0.1, 0.9, ny) * 0.92 + 0.08;
  float outside = smoothstep(-4.0, 14.0, dist);
  float nearShadow = 1.0 - smoothstep(-6.0, uShadow.y, shape(local - float2(0.0, uShadow.z)));
  float farShadow = 1.0 - smoothstep(-10.0, uShadow.y * 1.5, shape(local - float2(0.0, uShadow.z * 1.6)));
  float border = min(min(fragCoord.x, fragCoord.y), min(uSize.x - fragCoord.x, uSize.y - fragCoord.y));
  float sh = clamp((nearShadow + farShadow) * uShadow.x * vFade * outside, 0.0, 0.85) * smoothstep(0.0, 14.0, border);
  float4 outsideCol = float4(0.0, 0.0, 0.0, 1.0 - dim(1.0 - sh));

  float mask = 1.0 - smoothstep(-devicePx, devicePx, dist);
  if (mask <= 0.0) {
    return half4(outsideCol);
  }

  // Surface normal from the bevel's height field.
  float e = 1.25;
  float h = height(local);
  float2 grad = float2(height(local + float2(e, 0.0)) - h, height(local + float2(0.0, e)) - h) / e;
  float3 normal = normalize(float3(-grad * 42.0, 1.0));
  float depth = clamp(1.0 - h, 0.0, 1.0);
  float edge = 1.0 - smoothstep(0.0, uBevel * 0.35, -dist);
  float2 dir = normalize(float2(shape(local + float2(e, 0.0)) - dist, shape(local + float2(0.0, e)) - dist) + 1e-6);

  float3 glass = float3(0.0);
  if (uTextured > 0.5) {
    // Refraction: magnify the middle, bend inwards at the rim, split the colours slightly.
    float2 magnified = local / (uOptics.y * h + 1.0);
    float2 bend = -dir * uOptics.x * pow(edge, 1.6);
    float split = uOptics.z * 0.35;
    float lod = max(mix(uBlur.x, uBlur.y, pow(edge, 1.3)) + log2(max(uUnit / 2.27, 0.001)), 0.0);
    if (length(bend) * split * uUnit < 0.2) {
      glass = backdrop(magnified + bend, lod);
    } else {
      glass = float3(
        backdrop(magnified + bend * (1.0 + split), lod).r,
        backdrop(magnified + bend, lod).g,
        backdrop(magnified + bend * (1.0 - split), lod).b);
    }
    float grey = dot(glass, float3(0.2126, 0.7152, 0.0722));
    glass = max(mix(float3(grey), glass, uOptics.w), 0.0);
  } else {
    // Tinted glass: its own colour in the middle, thinning towards the rim.
    glass = mix(uSurface, uColor.rgb, 1.0 - edge * uEdgeClear);
  }

  // Top reflection.
  float top = (1.0 - smoothstep(-0.05, 0.75, ny)) * (1.0 - nx * 0.12) * uLook.w * 0.6 + uLook2.x;
  glass *= dim3(1.0 - float3(1.0, 1.0, 0.72) * top);

  // The tint over clear glass: a lens at rest is the flat highlight colour.
  glass = mix(glass, uColor.rgb, uColor.a * uTextured);

  // Inner shading: just inside the rim, a wide band on the left, a deep ring.
  float up = clamp(-dir.y, 0.0, 1.0);
  float right = clamp(dir.x, 0.0, 1.0);
  float left = clamp(-dir.x, 0.0, 1.0);
  float down = clamp(dir.y, 0.0, 1.0);
  float inner = uLook.z;
  float innerBand = smoothstep(uBevel * -0.19, uBevel * -0.024, dist);
  glass *= dim(1.0 - innerBand * (up + left * 0.6 + right * 0.3 + down * 0.15) * inner * 2.2);
  float deepBand = smoothstep(uBevel * -0.73, uBevel * -0.13, dist);
  glass *= dim(1.0 - deepBand * left * inner * 2.0);
  float hx = (dist + uBevel * 0.45) / (uBevel * 0.26);
  float ring = exp(-hx * hx);
  glass *= dim(1.0 - ring * (right * 0.9 + up * 0.5 + left * 0.4 + down * 0.3) * inner * 1.5);

  // Rim light and fresnel, lit like a studio: brightest on the right, softer on the left.
  float fresnel = pow(clamp(1.0 - normal.z, 0.0, 1.0), 6.0);
  float rimW = max(devicePx * 1.1, 1.0);
  float rimLine = 1.0 - smoothstep(0.0, rimW * 1.6, abs(dist + rimW * 1.8));
  float fall = exp(-(local.y / 30.0) * (local.y / 30.0));
  float studio = right * right * fall * 0.9 + down * down * 0.2 + left * left * 0.55;
  float3 rimCol = mix(float3(1.0), float3(0.6), left * 0.85);
  glass += rimCol * (rimLine * studio * uLook.x + fresnel * right * uLook2.y * step(0.001, uLook.x));

  // Press glow: light let in at one point, brightening the glass evenly from middle to rim.
  if (uGlow.w > 0.0) {
    float2 gd = (local - uGlow.xy) / max(uGlow.z, 1.0);
    float glow = uGlow.w * exp(-dot(gd, gd));
    float l = max(dot(glass, float3(0.2126, 0.7152, 0.0722)), 0.0001);
    glass *= pow(l, 1.0 / (1.0 + glow)) / l;
  }

  // Pointer light: white laid over the glass where the finger is, fading out at its radius.
  if (uLight.w > 0.0) {
    float white = uLight.w * max(1.0 - length(local - uLight.xy) / max(uLight.z, 0.001), 0.0);
    glass = mix(glass, float3(1.0), min(white, 1.0));
  }

  // Caustic: warm light gathering inside the bottom edge.
  glass += float3(1.0, 0.92, 0.86) * smoothstep(0.72, 0.98, depth) * down * uLook.y;

  return half4(mix(outsideCol, float4(clamp(glass, 0.0, 1.0), 1.0), mask));
}
"""
