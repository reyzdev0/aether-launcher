cmake_minimum_required(VERSION 3.22.1)
project("aether_jni")

add_library(
    aether_jni
    SHARED
    aether_jni_bridge.cpp
)

find_library(log-lib log)
find_library(android-lib android)
find_library(egl-lib EGL)
find_library(glesv3-lib GLESv3)

target_link_libraries(
    aether_jni
    ${log-lib}
    ${android-lib}
    ${egl-lib}
    ${glesv3-lib}
    dl
)
