#pragma once
// Arranque y bucle comunes a Android y al banco de pruebas de escritorio.
struct ImDrawData;
void shellInit(int w, int h, float density, const char* glsl);   // hay contexto GL
void shellContextLost();                                          // Android recreó la superficie
void shellResize(int w, int h);
void shellFrame(double dt);                                       // dibuja un fotograma
void shellKeyboard(int heightPx);
float shellOffset();                                              // cuánto se ha subido la pantalla por el teclado
void shellShutdown();
