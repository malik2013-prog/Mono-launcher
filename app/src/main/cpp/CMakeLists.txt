cmake_minimum_required(VERSION 3.22.1)
project("monolith_bridge" LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(monolith_bridge SHARED
    native-lib.cpp
)

find_library(log-lib log)
find_library(android-lib android)
find_library(egl-lib EGL)
find_library(gles3-lib GLESv3)

target_compile_options(monolith_bridge PRIVATE
    -O2
    -Wall
    -Wextra
    -Wno-unused-parameter
    -fvisibility=hidden
)

target_link_libraries(monolith_bridge
    ${android-lib}
    ${log-lib}
    ${egl-lib}
    ${gles3-lib}
    dl
    pthread
)
