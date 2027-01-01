cmake_minimum_required(VERSION 3.22)
project(xearth_android C)

set(XEARTH_BUILD_CLI OFF CACHE BOOL "" FORCE)
set(BUILD_TESTING OFF CACHE BOOL "" FORCE)
add_subdirectory(../../../../.. ${CMAKE_CURRENT_BINARY_DIR}/xearth)

set(SKY ../../../../../sky)
add_library(xearth_jni SHARED xearth_jni.c night.c tek.c
  ${SKY}/sky.c ${SKY}/sgp4.c ${SKY}/stars.c)
target_include_directories(xearth_jni PRIVATE ${SKY})
set_target_properties(xearth_jni PROPERTIES C_STANDARD 99)
target_compile_options(xearth_jni PRIVATE -Wall -Wextra)
target_link_libraries(xearth_jni PRIVATE xearth_core jnigraphics)
