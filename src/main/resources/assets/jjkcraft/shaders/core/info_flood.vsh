#version 150

in vec3 Position;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec2 scr;
void main() { scr = Position.xy * 0.5 + 0.5; gl_Position = ProjMat * ModelViewMat * vec4(Position.xy, 0.0, 1.0); }
