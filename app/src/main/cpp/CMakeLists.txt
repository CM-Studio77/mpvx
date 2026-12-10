cmake_minimum_required(VERSION 3.22.1)

# Support 16 KB ELF page alignment for Android 15/16+
add_link_options("-Wl,-z,max-page-size=16384")

project("mpvx_native" C)

# Guard against fdsan false-positives on API 36+ when libmpv spawns yt-dlp subprocesses.
add_library(android_compat SHARED android_compat.c)
target_link_libraries(android_compat log dl)

# Executable bridge hosted inside nativeLibraryDir so Android 10+ SELinux allows invoking yt-dlp.
add_executable(ytdl_wrapper ytdl_wrapper.c)
set_target_properties(ytdl_wrapper PROPERTIES OUTPUT_NAME "ytdl")
set_target_properties(ytdl_wrapper PROPERTIES PREFIX "lib" SUFFIX ".so")
target_link_libraries(ytdl_wrapper dl)
