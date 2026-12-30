#import "Common/ShaderLib/GLSLCompat.glsllib"

uniform sampler2D m_DiffuseMap;

#ifdef DISCARD_ALPHA
uniform float m_AlphaDiscardThreshold;
#endif
#ifdef OPACITY
uniform float m_Opacity;
#endif

varying vec2 texCoord;
varying vec3 vVertexColor;
varying vec3 vOverlay;
varying vec3 vGlow;
#ifdef ENVIRONMENT_MAP
uniform sampler2D m_EnvironmentMap;
varying vec2 environmentCoord;
#endif

void main() {
    vec4 diffuse = texture2D(m_DiffuseMap, texCoord);

    #ifdef DISCARD_ALPHA
        if (diffuse.a < m_AlphaDiscardThreshold) {
            discard;
        }
    #endif

    vec3 colour = vVertexColor * diffuse.rgb;

    // Highlight overlay (tag / flash): a second additive pass of a flat
    // colour over the same triangles, lit by the same vertex colour
    colour += vOverlay * vVertexColor;

    // Surface glow (water / lava): added on top, and opaque enough to show
    colour += vGlow;
#ifdef ENVIRONMENT_MAP
    // Not lit: the shine is as bright in the dark
    colour += texture2D(m_EnvironmentMap, environmentCoord).rgb;
#endif
    float alpha = max(diffuse.a, max(max(vGlow.r, vGlow.g), vGlow.b));
    #ifdef OPACITY
        alpha *= m_Opacity;
    #endif
    gl_FragColor = vec4(colour, alpha);
}
