find_library(XEARTH_APPKIT AppKit)
find_library(XEARTH_SCREENSAVER ScreenSaver)
find_library(XEARTH_COREGRAPHICS CoreGraphics)
if(NOT XEARTH_APPKIT OR NOT XEARTH_SCREENSAVER OR NOT XEARTH_COREGRAPHICS)
  message(FATAL_ERROR "The macOS screensaver requires the macOS SDK frameworks")
endif()

set(notices "${PROJECT_SOURCE_DIR}/LICENSE"
  "${PROJECT_SOURCE_DIR}/third_party/ADOBE-FONT-LICENSE.txt")
set_source_files_properties(${notices} PROPERTIES MACOSX_PACKAGE_LOCATION Resources)
add_library(xearth_saver MODULE XEarthSaver.m ${notices})
set_target_properties(xearth_saver PROPERTIES BUNDLE TRUE BUNDLE_EXTENSION saver
  OUTPUT_NAME xearth PREFIX ""
  LIBRARY_OUTPUT_DIRECTORY "${CMAKE_BINARY_DIR}/screensaver"
  MACOSX_BUNDLE_INFO_PLIST "${CMAKE_CURRENT_SOURCE_DIR}/Info.plist.in")
target_compile_options(xearth_saver PRIVATE -fobjc-arc -Wall -Wextra)
target_link_libraries(xearth_saver PRIVATE xearth_core
  "${XEARTH_APPKIT}" "${XEARTH_SCREENSAVER}" "${XEARTH_COREGRAPHICS}")

if(BUILD_TESTING)
  find_library(XEARTH_IMAGEIO ImageIO)
  add_executable(test_saver SmokeTest.m)
  target_compile_options(test_saver PRIVATE -fobjc-arc -Wall -Wextra)
  target_link_libraries(test_saver PRIVATE
    "${XEARTH_APPKIT}" "${XEARTH_SCREENSAVER}" "${XEARTH_COREGRAPHICS}"
    "${XEARTH_IMAGEIO}")
  add_dependencies(test_saver xearth_saver)
  add_test(NAME macos_saver_bundle COMMAND test_saver
    "$<TARGET_BUNDLE_DIR:xearth_saver>")
endif()
