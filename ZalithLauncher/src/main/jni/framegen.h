#pragma once
#include <EGL/egl.h>

// Call with the finished frame in the back buffer, right before the normal eglSwapBuffers.
// May present one generated frame first; the back buffer holds the real frame again on return.
void framegen_before_swap(EGLSurface surface, EGLBoolean (*swap)(EGLDisplay, EGLSurface));
