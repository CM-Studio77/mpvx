#include <dlfcn.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <wchar.h>

typedef int (*Py_BytesMain_t)(int argc, char **argv);
typedef void (*Py_SetProgramName_t)(const wchar_t *);

int main(int argc, char *argv[]) {
    const char *python_lib = getenv("YTDL_PYTHON");
    const char *script_path = getenv("YTDL_SCRIPT");

    if (!python_lib || strlen(python_lib) == 0) {
        python_lib = "libpython.so";
    }

    void *handle = dlopen(python_lib, RTLD_NOW | RTLD_GLOBAL);
    if (!handle) {
        handle = dlopen("libpython.so", RTLD_NOW | RTLD_GLOBAL);
    }
    if (!handle) {
        fprintf(stderr, "libytdl: failed to load %s: %s\n", python_lib, dlerror());
        return 127;
    }

    Py_SetProgramName_t Py_SetProgramName = (Py_SetProgramName_t)dlsym(handle, "Py_SetProgramName");
    if (Py_SetProgramName && argc > 0 && argv[0]) {
        wchar_t wprog[512];
        size_t conv = mbstowcs(wprog, argv[0], 511);
        if (conv != (size_t)-1 && conv <= 511) {
            wprog[conv] = L'\0';
            Py_SetProgramName(wprog);
        }
    }

    Py_BytesMain_t Py_BytesMain = (Py_BytesMain_t)dlsym(handle, "Py_BytesMain");
    if (!Py_BytesMain) {
        fprintf(stderr, "libytdl: Py_BytesMain symbol missing\n");
        dlclose(handle);
        return 127;
    }

    int result;
    if (script_path && strlen(script_path) > 0) {
        if (argc < 0 || argc > 1024) {
            dlclose(handle);
            return 1;
        }
        int new_argc = argc + 1;
        char **python_argv = (char **)malloc((size_t)(new_argc + 1) * sizeof(char *));
        if (!python_argv) {
            dlclose(handle);
            return 1;
        }

        python_argv[0] = (char *)"python";
        python_argv[1] = (char *)script_path;
        for (int i = 1; i < argc; i++) {
            python_argv[i + 1] = argv[i];
        }
        python_argv[new_argc] = NULL;

        result = Py_BytesMain(new_argc, python_argv);
        free(python_argv);
    } else {
        result = Py_BytesMain(argc, argv);
    }

    return result;
}
