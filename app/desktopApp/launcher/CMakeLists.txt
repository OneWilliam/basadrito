cmake_minimum_required(VERSION 3.22)
project(BasadritoLauncher LANGUAGES CXX RC)

if(NOT WIN32 OR NOT CMAKE_SIZEOF_VOID_P EQUAL 8)
    message(FATAL_ERROR "BasadritoLauncher requires Windows x64")
endif()

set(VELOPACK_SDK "" CACHE PATH "Path to the extracted Velopack C SDK")
find_path(VELOPACK_INCLUDE_DIR Velopack.hpp PATHS "${VELOPACK_SDK}/include" NO_DEFAULT_PATH REQUIRED)
find_library(VELOPACK_LIBRARY velopack_libc_win_x64_msvc PATHS "${VELOPACK_SDK}/lib-static" NO_DEFAULT_PATH REQUIRED)
add_executable(BasadritoLauncher WIN32 main.cpp launcher.rc)
target_compile_features(BasadritoLauncher PRIVATE cxx_std_20)
target_compile_definitions(BasadritoLauncher PRIVATE UNICODE _UNICODE WIN32_LEAN_AND_MEAN NOMINMAX)
target_include_directories(BasadritoLauncher SYSTEM PRIVATE "${VELOPACK_INCLUDE_DIR}")
target_link_libraries(BasadritoLauncher PRIVATE "${VELOPACK_LIBRARY}" bcrypt crypt32 ntdll ole32
    userenv version winhttp ws2_32 advapi32 shell32 secur32)
set_property(TARGET BasadritoLauncher PROPERTY MSVC_RUNTIME_LIBRARY "MultiThreaded$<$<CONFIG:Debug>:Debug>")
