#version 150

in vec3 Position;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec3 obj;
out vec3 viewPos;
out vec3 viewN;
void main() {
    vec4 vp = ModelViewMat * vec4(Position, 1.0);
    obj = Position; viewPos = vp.xyz; viewN = mat3(ModelViewMat) * Position;
    gl_Position = ProjMat * vp;
}
