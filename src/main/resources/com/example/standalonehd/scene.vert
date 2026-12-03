#version 330 core
layout (location = 0) in vec3 aPos;
layout (location = 1) in vec3 aColor;
layout (location = 2) in vec3 aNormal;

out vec3 vColor;
out vec3 vNormal;
out vec3 vWorldPos;

uniform mat4 uViewProj;

void main()
{
    vColor = aColor;
    vNormal = aNormal;
    vWorldPos = aPos;
    // OSRS Y-axis points downward, so negate Y in view-projection
    gl_Position = uViewProj * vec4(aPos.x, -aPos.y, aPos.z, 1.0);
}

