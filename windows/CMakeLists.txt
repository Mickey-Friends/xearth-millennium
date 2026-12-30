enable_language(RC)
add_executable(xearth_win WIN32 xearth_win.c xearth.rc)
set_target_properties(xearth_win PROPERTIES OUTPUT_NAME xearth
  C_STANDARD 99)
target_link_libraries(xearth_win PRIVATE xearth_core gdi32 user32)
# One file to copy and run: no runtime DLLs beside it.
target_link_options(xearth_win PRIVATE -static)
xearth_c_settings(xearth_win)
