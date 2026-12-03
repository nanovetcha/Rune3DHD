#version 330 core
in vec3 vColor;
in vec3 vNormal;
in vec3 vWorldPos;

out vec4 FragColor;

uniform vec3 uCameraPos;
uniform vec3 uSunDir;

vec3 acesToneMap(vec3 x)
{
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

void main()
{
    vec3 norm = normalize(vec3(vNormal.x, -vNormal.y, vNormal.z));
    vec3 sunDir = normalize(uSunDir);

    // 1. Directional Sunlight + Hemisphere Sky/Ground Ambient
    float diff = max(dot(norm, sunDir), 0.0);
    vec3 skyAmbient = mix(vec3(0.14, 0.16, 0.19), vec3(0.32, 0.38, 0.46), norm.y * 0.5 + 0.5);
    vec3 lit = vColor * (skyAmbient + vec3(1.15, 1.08, 0.96) * diff);

    // 2. Moody Volumetric Distance Mist
    float dist = length(vWorldPos - uCameraPos);
    float fogFactor = 1.0 - exp(-dist * 0.00028);
    vec3 fogColor = vec3(0.12, 0.15, 0.18);
    vec3 finalColor = mix(lit, fogColor, clamp(fogFactor, 0.0, 0.92));

    // 3. ACES Tone Mapping + Gamma Correction
    finalColor = pow(acesToneMap(finalColor), vec3(1.0 / 2.2));
    FragColor = vec4(finalColor, 1.0);
}

