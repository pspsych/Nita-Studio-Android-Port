// Puente entre la actividad de Android y el editor.
#include "core/audio.h"
#include "core/platform.h"
#include "core/shell.h"
#include "core/util.h"
#include "ui/app.h"
#include <android/asset_manager_jni.h>
#include <android/log.h>
#include <jni.h>
#include <unistd.h>

static JavaVM* g_vm; static jobject g_act; static AAssetManager* g_am; static std::atomic<bool> g_storage{false}; static std::string g_public; static bool g_ready = false; static std::function<void(std::string)> g_pick; static double g_last = 0;
static JNIEnv* env() { JNIEnv* e = nullptr; if (g_vm->GetEnv((void**)&e, JNI_VERSION_1_6) != JNI_OK) g_vm->AttachCurrentThread(&e, nullptr); return e; }
static std::string from(JNIEnv* e, jstring s) {   // UTF-16 -> UTF-8 de verdad (el de JNI es "modificado" y rompe los emojis)
    std::string o; if (!s) return o; jsize n = e->GetStringLength(s); const jchar* c = e->GetStringChars(s, nullptr); for (jsize i = 0; i < n; ++i) { uint32_t u = c[i]; if (u >= 0xD800 && u < 0xDC00 && i + 1 < n) u = 0x10000 + ((u - 0xD800) << 10) + (c[++i] - 0xDC00); if (u < 0x80) o += (char)u; else if (u < 0x800) { o += (char)(0xC0 | u >> 6); o += (char)(0x80 | (u & 63)); } else if (u < 0x10000) { o += (char)(0xE0 | u >> 12); o += (char)(0x80 | (u >> 6 & 63)); o += (char)(0x80 | (u & 63)); } else { o += (char)(0xF0 | u >> 18); o += (char)(0x80 | (u >> 12 & 63)); o += (char)(0x80 | (u >> 6 & 63)); o += (char)(0x80 | (u & 63)); } } e->ReleaseStringChars(s, c); return o;
}
static jstring to(JNIEnv* e, const std::string& s) {
    std::vector<jchar> o; for (size_t i = 0; i < s.size();) { uint8_t c = (uint8_t)s[i]; uint32_t u; int n; if (c < 0x80) { u = c; n = 1; } else if (c >> 5 == 6) { u = c & 31; n = 2; } else if (c >> 4 == 14) { u = c & 15; n = 3; } else if (c >> 3 == 30) { u = c & 7; n = 4; } else { u = '?'; n = 1; } if (i + (size_t)n > s.size()) break; for (int k = 1; k < n; ++k) u = u << 6 | ((uint8_t)s[i + (size_t)k] & 63); i += (size_t)n; if (u >= 0x10000) { u -= 0x10000; o.push_back((jchar)(0xD800 + (u >> 10))); o.push_back((jchar)(0xDC00 + (u & 1023))); } else o.push_back((jchar)u); } return e->NewString(o.data(), (jsize)o.size());
}
static jmethodID method(JNIEnv* e, const char* n, const char* sig) { jclass c = e->GetObjectClass(g_act); jmethodID m = e->GetMethodID(c, n, sig); e->DeleteLocalRef(c); return m; }
static void callS(const char* n, const std::string& s) { JNIEnv* e = env(); jstring j = to(e, s); e->CallVoidMethod(g_act, method(e, n, "(Ljava/lang/String;)V"), j); e->DeleteLocalRef(j); }
static void callB(const char* n, bool b) { JNIEnv* e = env(); e->CallVoidMethod(g_act, method(e, n, "(Z)V"), (jboolean)b); }
static void call(const char* n) { JNIEnv* e = env(); e->CallVoidMethod(g_act, method(e, n, "()V")); }

namespace plat {
bool hasStorage() { return g_storage; }
void requestStorage() { call("jRequestStorage"); }
void setClipboard(const char* t) { callS("jSetClip", t ? t : ""); }
std::string getClipboard() { JNIEnv* e = env(); jstring s = (jstring)e->CallObjectMethod(g_act, method(e, "jGetClip", "()Ljava/lang/String;")); std::string o = from(e, s); e->DeleteLocalRef(s); return o; }
void showKeyboard(bool b) { callB("jKeyboard", b); }
void pickFile(const char* mime, std::function<void(std::string)> done) { g_pick = std::move(done); callS("jPick", mime); }
void shareFile(const std::string& p) { callS("jShare", p); }
bool launchPackage(const std::vector<std::string>& v) { std::string s; for (auto& p : v) s += (s.empty() ? "" : ";") + p; JNIEnv* e = env(); jstring j = to(e, s); bool r = e->CallBooleanMethod(g_act, method(e, "jLaunch", "(Ljava/lang/String;)Z"), j); e->DeleteLocalRef(j); return r; }
void toast(const std::string& s) { callS("jToast", s); }
bool readAsset(const std::string& n, std::string& o) { AAsset* a = AAssetManager_open(g_am, n.c_str(), AASSET_MODE_BUFFER); if (!a) return false; o.resize((size_t)AAsset_getLength(a)); size_t p = 0; while (p < o.size()) { int r = AAsset_read(a, &o[p], o.size() - p); if (r <= 0) break; p += (size_t)r; } AAsset_close(a); return p == o.size(); }
void quit() { saveSettings(); call("jQuit"); }
void keepAwake(bool b) { callB("jKeepAwake", b); }
}
static ImGuiKey keyOf(int k) {
    if (k >= 29 && k <= 54) return (ImGuiKey)(ImGuiKey_A + k - 29); if (k >= 7 && k <= 16) return (ImGuiKey)(ImGuiKey_0 + k - 7); if (k >= 131 && k <= 142) return (ImGuiKey)(ImGuiKey_F1 + k - 131);
    switch (k) { case 19: return ImGuiKey_UpArrow; case 20: return ImGuiKey_DownArrow; case 21: return ImGuiKey_LeftArrow; case 22: return ImGuiKey_RightArrow; case 61: return ImGuiKey_Tab; case 62: return ImGuiKey_Space; case 66: return ImGuiKey_Enter; case 160: return ImGuiKey_KeypadEnter; case 67: return ImGuiKey_Backspace; case 112: return ImGuiKey_Delete; case 111: return ImGuiKey_Escape; case 122: return ImGuiKey_Home; case 123: return ImGuiKey_End; case 92: return ImGuiKey_PageUp; case 93: return ImGuiKey_PageDown; default: return ImGuiKey_None; }
}
#define N(ret, name) extern "C" JNIEXPORT ret JNICALL Java_io_github_nitastudio_android_MainActivity_##name
extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) { g_vm = vm; return JNI_VERSION_1_6; }
N(void, nInit)(JNIEnv* e, jclass, jobject act, jobject am, jstring root, jstring fallback, jstring work, jstring ffmpeg, jboolean granted) {
    if (g_act) e->DeleteGlobalRef(g_act); g_act = e->NewGlobalRef(act); static jobject keep = nullptr; if (keep) e->DeleteGlobalRef(keep); keep = e->NewGlobalRef(am); g_am = AAssetManager_fromJava(e, am); g_public = from(e, root); g_storage = granted;
    plat::paths.fallback = from(e, fallback); plat::paths.cache = from(e, work); plat::paths.ffmpeg = from(e, ffmpeg); plat::paths.root = granted ? g_public : plat::paths.fallback; mkdirs(plat::paths.root); mkdirs(plat::paths.cache); setenv("HOME", plat::paths.cache.c_str(), 1); setenv("TMPDIR", plat::paths.cache.c_str(), 1);
    if (granted && isDir(plat::paths.fallback)) storageGranted();   // mods hechos cuando aún no había permiso
}
N(void, nSurface)(JNIEnv*, jclass, jint w, jint h, jfloat density, jboolean fresh) { if (!g_ready) { shellInit(w, h, density, "#version 300 es"); g_ready = true; } else { shellResize(w, h); if (fresh) shellContextLost(); } }
N(void, nFrame)(JNIEnv*, jclass) { if (!g_ready) return; double t = now(), dt = g_last > 0 ? std::min(t - g_last, 0.25) : 1 / 60.0; g_last = t; shellFrame(dt); }
N(void, nTouch)(JNIEnv*, jclass, jint a, jint n, jfloat x0, jfloat y0, jfloat x1, jfloat y1) { if (!g_ready) return; float off = shellOffset(), p[4] = {x0, y0 + off, x1, y1 + off}; touchEvent(a, n, p); }
N(void, nMouse)(JNIEnv*, jclass, jfloat x, jfloat y, jfloat wheel, jint b) { if (!g_ready) return; ImGuiIO& io = ImGui::GetIO(); io.AddMouseSourceEvent(ImGuiMouseSource_Mouse); io.AddMousePosEvent(x, y + shellOffset()); io.AddMouseButtonEvent(0, b & 1); io.AddMouseButtonEvent(1, (b & 2) != 0); io.AddMouseButtonEvent(2, (b & 4) != 0); if (wheel != 0) io.AddMouseWheelEvent(0, wheel); }
N(void, nText)(JNIEnv* e, jclass, jstring s) { if (g_ready) ImGui::GetIO().AddInputCharactersUTF8(from(e, s).c_str()); }
N(void, nKey)(JNIEnv*, jclass, jint k, jboolean down, jint m) { if (!g_ready) return; ImGuiIO& io = ImGui::GetIO(); io.AddKeyEvent(ImGuiMod_Ctrl, m & 1); io.AddKeyEvent(ImGuiMod_Shift, (m & 2) != 0); io.AddKeyEvent(ImGuiMod_Alt, (m & 4) != 0); ImGuiKey q = keyOf(k); if (q != ImGuiKey_None) io.AddKeyEvent(q, down); }
N(void, nKeyboard)(JNIEnv*, jclass, jint h) { if (g_ready) shellKeyboard(h); }
N(void, nBack)(JNIEnv*, jclass) { if (g_ready) app.exitAsk = true; }
N(void, nPicked)(JNIEnv* e, jclass, jstring p) { auto f = std::move(g_pick); g_pick = nullptr; if (f) f(from(e, p)); }
N(void, nPermission)(JNIEnv*, jclass, jboolean ok) { if (g_public.empty()) return; plat::paths.root = ok ? g_public : plat::paths.fallback; mkdirs(plat::paths.root); g_storage = ok; }
N(void, nPause)(JNIEnv*, jclass, jboolean p) { if (!g_ready) return; audio::pauseDevice(p); if (p) saveSettings(); else { g_last = 0; explorerRefresh(); } }
