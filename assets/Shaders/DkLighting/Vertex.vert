#import "Common/ShaderLib/GLSLCompat.glsllib"
#import "Common/ShaderLib/Instancing.glsllib"
#import "Shaders/DkLighting/DkFalloff.glsllib"
#ifdef ENVIRONMENT_MAP
#import "Shaders/DkLighting/EnvironmentMap.glsllib"
varying vec2 environmentCoord;
#endif

// Must match SceneLights.MAX_LIGHTS.
#define DK_MAX_LIGHTS 3084

uniform vec4 m_Ambient;
uniform vec4 m_Tint;
uniform vec4 m_TintOverlay;
uniform float m_MinLight;
uniform float m_RockFloor;
uniform float m_AmbientScale;
#ifdef MESH_CENTER
uniform vec3 m_MeshCenter;
#endif
#ifdef CREATURE_PLACE
uniform vec3 m_CreaturePlace;
#endif
#ifdef ANIMATED_TILES
uniform float g_Time;
uniform int m_NumberOfTiles;
uniform int m_Speed;
#endif
#ifdef AMBIENT_MAP
uniform sampler2D m_AmbientMap;
uniform vec2 m_AmbientMapSize;
#endif
// Every light near the camera, shared by all terrain materials (see
// SceneLights): texel 0 = (light count, global ambient rgb); then three
// texels per light: (position xyz, radius), (colour rgb, intensity),
// (flags, 0, 0, 0). Flags:
//   bit 0 (1): use the smooth monotonic falloff (the cursor light), else the
//              exact falloff
//   bit 1 (2): the light may shine on unexplored ground (the claim-scan
//              glow and the cursor / "hand" light); every other light fades
//              out over unexplored tiles
//   bit 2 (4): the light yields to torches (water / lava glow): a torch
//              overrules it in proportion to how strongly the torch lights
//              the vertex
//   bit 3 (8): the light is a torch
//   bit 5 (32): the light is carried by a game object
//   bit 6 (64): the light belongs to an effect. It and the light of an object
//              reach a model by its centre and only light the faces towards
//              them, tops too
//   bit 7 (128): the light of a terrain, a creature gets it from all sides
#ifdef LIGHT_DATA
uniform sampler2D m_LightData;
#endif

attribute vec3 inPosition;
attribute vec3 inNormal;
attribute vec2 inTexCoord;

varying vec2 texCoord;
varying vec3 vVertexColor;
varying vec3 vOverlay;
varying vec3 vGlow;

void main() {
    vec4 modelSpacePos = vec4(inPosition, 1.0);
    gl_Position = TransformWorldViewProjection(modelSpacePos);
    texCoord = inTexCoord;
#ifdef ANIMATED_TILES
    float tiles = float(m_NumberOfTiles);
    float selectedTile = floor(g_Time * float(m_Speed));
    texCoord.x = (texCoord.x + mod(selectedTile, tiles)) / tiles;
#endif

    vec3 worldPos = TransformWorld(modelSpacePos).xyz;
    vec3 worldNormal = normalize(TransformWorldNormal(inNormal));
#ifdef ENVIRONMENT_MAP
    environmentCoord = environmentTexCoord(worldPos, worldNormal, g_ViewMatrix);
#endif

#ifdef AMBIENT_MAP
    // Texel centres sit at tile + 0.5, so linear filtering blends the
    // ambient of neighbouring tiles across each tile (stored halved). The
    // alpha holds the lighting reveal flag (exploration or Sight of Evil): a
    // vertex touching unrevealed ground is partly (or wholly) darkened.
    // Tile i is centred on world coordinate i (not i + 0.5), hence the shift
    vec4 tileData = textureLod(m_AmbientMap, (worldPos.xz + 0.5) / m_AmbientMapSize, 0.0);
    vec3 tileAmbient = tileData.rgb * 2.0 * m_AmbientScale;
    float explored = tileData.a;
#else
    vec3 tileAmbient = m_Ambient.rgb;
    float explored = 1.0;
#endif

    vec3 globalAmbient = vec3(0.0);
    int numLights = 0;
#ifdef LIGHT_DATA
    vec4 header = texelFetch(m_LightData, ivec2(0, 0), 0);
    numLights = int(header.x + 0.5);
    globalAmbient = header.yzw;
#endif

    // Unexplored ground is completely black: no tile or global ambient, no floor
    vec3 sum = (tileAmbient + globalAmbient) * explored;
#ifdef LIGHT_DATA
    vec3 yieldingSum = vec3(0.0);
    float torchStrength = 0.0;
    for (int i = 0; i < DK_MAX_LIGHTS; i++) {
        if (i >= numLights) {
            break;
        }
        int base = 1 + 3 * i;
        vec4 posRadius = texelFetch(m_LightData, ivec2(base, 0), 0);
        vec4 colorIntensity = texelFetch(m_LightData, ivec2(base + 1, 0), 0);
        int flags = int(texelFetch(m_LightData, ivec2(base + 2, 0), 0).x + 0.5);
#ifdef IGNORE_OBJECT_LIGHTS
        if ((flags & 32) != 0) {
            continue;
        }
#endif
        // Coloured light (torches, creatures, effects, explored terrain) must
        // not reveal unexplored ground; only the claim-scan glow and the
        // cursor do
        float visibility = (flags & 2) != 0 ? 1.0 : explored;
        vec3 contribution;
#ifdef MESH_CENTER
        if ((flags & (32 | 64)) != 0) {
            contribution = visibility * dkMeshCenterLightContribution(worldPos, worldNormal, m_MeshCenter,
                    posRadius.xyz, posRadius.w, colorIntensity.rgb, colorIntensity.w);
        } else
#endif
#ifdef CREATURE_PLACE
        if ((flags & 128) != 0) {
            contribution = visibility * dkFlatLightContribution(m_CreaturePlace, posRadius.xyz, posRadius.w,
                    colorIntensity.rgb, colorIntensity.w);
        } else
#endif
        contribution = visibility * dkPointLightContribution(worldPos, worldNormal, posRadius.xyz,
                posRadius.w, colorIntensity.rgb, colorIntensity.w, (flags & 1) != 0);
        if ((flags & 8) != 0) {
            // How far into its own colour this torch lights the vertex, 0..1 (measured before the edge tint)
            float peak = max(colorIntensity.r, max(colorIntensity.g, colorIntensity.b));
            float lit = max(contribution.r, max(contribution.g, contribution.b));
            torchStrength = max(torchStrength, peak > 0.0 ? lit / peak : 0.0);
            contribution = dkTorchEdgeTint(contribution, colorIntensity.rgb);
        }
        if ((flags & 4) != 0) {
            yieldingSum += contribution;
        } else {
            sum += contribution;
        }
    }
    // A torch overrules water and lava glow, so its colour stays pure where
    // it is strong and the glow fades back in towards the edge of its reach
    sum += yieldingSum * (1.0 - clamp(torchStrength, 0.0, 1.0));
#endif

    // m_MinLight is 0 for solid terrain: explored rock and walls that no
    // light reaches stay black, like fog of war
    vec3 lit = dkSoftClampFloor(sum, explored * m_MinLight);
    lit = max(lit, vec3(m_RockFloor * explored));

    // Tile highlight, as in the original game: the
    // mode colour is ADDED to every vertex (so a tagged block is at least
    // half bright even in the dark, with a blue bias), clamped to the display
    // range; the fragment shader then adds the overlay colour, scaled by this
    // same vertex colour, on top of the texture.
    vec3 tint = m_Tint.rgb;
    if (tint.r + tint.g + tint.b > 0.0) {
        lit = min(lit + tint, vec3(1.0));
    }
    vOverlay = m_TintOverlay.rgb;
    vVertexColor = lit;
    vGlow = vec3(0.0);
}
