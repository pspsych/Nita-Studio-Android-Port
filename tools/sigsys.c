/* Android (8.0 o más) mata a un proceso con SIGSYS cuando usa una llamada al sistema que no está en su lista.
 * musl prueba primero las llamadas nuevas y, si el sistema responde "no existe" (ENOSYS), usa las antiguas.
 * Este manejador convierte ese SIGSYS en ENOSYS para que ffmpeg siga funcionando en cualquier versión. */
#define _GNU_SOURCE
#include <errno.h>
#include <signal.h>
#include <ucontext.h>
static void on_sigsys(int s, siginfo_t *i, void *c) {
    ucontext_t *u = c; (void)s; (void)i;
#if defined(__aarch64__)
    u->uc_mcontext.regs[0] = (unsigned long)-ENOSYS;
#elif defined(__arm__)
    u->uc_mcontext.arm_r0 = (unsigned long)-ENOSYS;
#elif defined(__x86_64__)
    u->uc_mcontext.gregs[REG_RAX] = -ENOSYS;
#endif
}
__attribute__((constructor(101))) static void sigsys_init(void) {
    struct sigaction a = {0}; a.sa_sigaction = on_sigsys; a.sa_flags = SA_SIGINFO | SA_NODEFER | SA_RESTART; sigaction(SIGSYS, &a, 0);
}
