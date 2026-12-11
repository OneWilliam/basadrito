cmake_minimum_required(VERSION 3.22)
project(BasadritoWindows LANGUAGES CXX RC)
if(NOT WIN32 OR NOT CMAKE_SIZEOF_VOID_P EQUAL 8)
    message(FATAL_ERROR "BasadritoWindows requires Windows x64")
endif()

set(WINDOWS_APP_SDK "" CACHE PATH "Path to the .winapp directory produced by winapp restore")
set(BASADRITO_CORE "" CACHE FILEPATH "Path to basadrito_core.dll produced by Gradle")
if(NOT EXISTS "${WINDOWS_APP_SDK}/include/winrt/Microsoft.UI.Xaml.h")
    message(FATAL_ERROR "Restore the Windows App SDK before configuring the native app")
endif()

include(room-schema.cmake)
add_executable(Basadrito WIN32 main.cpp session.cpp accounts.cpp basadrito.rc)
target_include_directories(Basadrito PRIVATE "${CMAKE_CURRENT_BINARY_DIR}")
target_sources(Basadrito PRIVATE windows.manifest)
target_compile_features(Basadrito PRIVATE cxx_std_20)
target_compile_options(Basadrito PRIVATE /bigobj /utf-8)
target_compile_definitions(Basadrito PRIVATE UNICODE _UNICODE NOMINMAX WIN32_LEAN_AND_MEAN)
target_include_directories(Basadrito SYSTEM PRIVATE "${WINDOWS_APP_SDK}/include")
target_link_directories(Basadrito PRIVATE "${WINDOWS_APP_SDK}/lib/x64")
target_link_libraries(Basadrito PRIVATE WindowsApp OneCoreUap Microsoft.WindowsAppRuntime.Bootstrap ncrypt ole32 comctl32 shell32 advapi32)
set_property(TARGET Basadrito PROPERTY MSVC_RUNTIME_LIBRARY "MultiThreaded$<$<CONFIG:Debug>:Debug>")

add_custom_command(TARGET Basadrito POST_BUILD
    COMMAND ${CMAKE_COMMAND} -E copy_if_different
        "${WINDOWS_APP_SDK}/bin/x64/Microsoft.WindowsAppRuntime.Bootstrap.dll"
        "$<TARGET_FILE_DIR:Basadrito>"
)
if(BASADRITO_CORE)
    add_custom_command(TARGET Basadrito POST_BUILD
        COMMAND ${CMAKE_COMMAND} -E copy_if_different "${BASADRITO_CORE}" "$<TARGET_FILE_DIR:Basadrito>"
    )
endif()
