#pragma once
// Lo que cambia entre Android y el banco de pruebas de escritorio.
#include <functional>
#include <string>
#include <vector>

namespace plat {
struct Paths {
    std::string root;      // carpeta de mods: /storage/emulated/0/NitaStudio
    std::string fallback;  // carpeta privada que se usa mientras no haya permiso
    std::string cache;     // temporales
    std::string ffmpeg;    // ejecutable de ffmpeg
};
extern Paths paths;

bool hasStorage();              // ¿hay permiso de archivos?
void requestStorage();          // muestra la petición del sistema
void setClipboard(const char* text);
std::string getClipboard();
void showKeyboard(bool show);
void pickFile(const char* mime, std::function<void(std::string)> done);  // selector de Android; copia a cache
void shareFile(const std::string& path);
bool launchPackage(const std::vector<std::string>& packages);
void toast(const std::string& text);
bool readAsset(const std::string& name, std::string& out);
void quit();
void keepAwake(bool on);
}
