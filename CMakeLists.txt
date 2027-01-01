cmake_minimum_required(VERSION 3.16)
project(xearth VERSION 1.1 LANGUAGES C)

set(CMAKE_C_STANDARD 99)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_C_EXTENSIONS OFF)
option(XEARTH_BUILD_CLI "Build the xearth command line program" ON)
option(XEARTH_X11 "Include the X11 backend in the command line program" ON)
option(XEARTH_BUILD_MACOS_SAVER "Build the native macOS screensaver bundle" OFF)

option(XEARTH_BUILD_WINDOWS_VIEWER "Build the Windows viewer (MinGW)" OFF)

if(WIN32 AND NOT MSVC)
  # xearth 1.1 counts on u_char and random(); see windows/compat.h.
  add_compile_options("SHELL:-include ${CMAKE_CURRENT_SOURCE_DIR}/windows/compat.h")
endif()

function(xearth_c_settings target)
  target_compile_definitions(${target} PRIVATE _DEFAULT_SOURCE _DARWIN_C_SOURCE)
  if(CMAKE_C_COMPILER_ID MATCHES "GNU|Clang|AppleClang")
    # The original renderer uses assertions for its internal invariants.
    target_compile_options(${target} PRIVATE -UNDEBUG -Wall -Wextra
      -Wstrict-prototypes -Werror=implicit-function-declaration)
  endif()
endfunction()

add_library(xearth_core STATIC api.c bitmap.c dither.c extarr.c mapdata.c
  markers.c overlay.c render.c scan.c scene.c sunpos.c)
set_target_properties(xearth_core PROPERTIES POSITION_INDEPENDENT_CODE ON)
target_include_directories(xearth_core PUBLIC ${CMAKE_CURRENT_SOURCE_DIR})
target_link_libraries(xearth_core PUBLIC m)
xearth_c_settings(xearth_core)
if(WIN32)
  target_sources(xearth_core PRIVATE windows/random.c)
endif()

if(XEARTH_BUILD_CLI)
  find_package(PNG 1.6 REQUIRED)
  add_executable(xearth xearth.c gif.c gifout.c png_output.c ppm.c)
  xearth_c_settings(xearth)
  target_link_libraries(xearth PRIVATE xearth_core PNG::PNG)
  if(XEARTH_X11)
    find_package(X11 REQUIRED)
    target_sources(xearth PRIVATE x11.c resources.c)
    target_compile_definitions(xearth PRIVATE XEARTH_X11)
    target_link_libraries(xearth PRIVATE X11::X11 X11::Xt)
  endif()
endif()

include(CTest)
if(BUILD_TESTING)
  add_executable(test_sky tests/test_sky.c sky/sky.c sky/sgp4.c sky/stars.c)
  xearth_c_settings(test_sky)
  target_include_directories(test_sky PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}
    ${CMAKE_CURRENT_SOURCE_DIR}/sky)
  target_link_libraries(test_sky PRIVATE m)
  add_test(NAME sky COMMAND test_sky)

  add_executable(test_core tests/test_core.c)
  xearth_c_settings(test_core)
  target_link_libraries(test_core PRIVATE xearth_core)
  add_test(NAME core_frame_api COMMAND test_core)

  if(XEARTH_BUILD_CLI)
    find_package(Python3 COMPONENTS Interpreter QUIET)
    if(Python3_FOUND)
      execute_process(COMMAND ${Python3_EXECUTABLE} -c "import PIL"
        RESULT_VARIABLE have_pillow OUTPUT_QUIET ERROR_QUIET)
    endif()
    if(Python3_FOUND AND have_pillow EQUAL 0)
      add_test(NAME golden_frames COMMAND ${Python3_EXECUTABLE}
        ${CMAKE_CURRENT_SOURCE_DIR}/tests/golden.py $<TARGET_FILE:xearth>)
      set(XEARTH_TEST_XFONT_PATH "" CACHE PATH "Fonts directory for the exact Xvfb tests (containing the 75dpi Helvetica font)")
      if(XEARTH_X11 AND XEARTH_TEST_XFONT_PATH)
        add_test(NAME golden_x11 COMMAND ${Python3_EXECUTABLE}
          ${CMAKE_CURRENT_SOURCE_DIR}/tests/golden.py $<TARGET_FILE:xearth>
          --x11-font-path ${XEARTH_TEST_XFONT_PATH})
      endif()
    else()
      message(STATUS "Golden image tests disabled: install Python 3 and Pillow")
    endif()
  endif()
endif()

if(XEARTH_BUILD_WINDOWS_VIEWER)
  add_subdirectory(windows)
endif()

if(XEARTH_BUILD_MACOS_SAVER)
  if(NOT CMAKE_SYSTEM_NAME STREQUAL "Darwin")
    message(FATAL_ERROR "XEARTH_BUILD_MACOS_SAVER requires macOS and its SDK")
  endif()
  enable_language(OBJC)
  add_subdirectory(macos)
endif()
