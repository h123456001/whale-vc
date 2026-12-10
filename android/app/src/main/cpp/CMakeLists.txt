cmake_minimum_required(VERSION 3.22.1)
project(whale_dsp_rack LANGUAGES CXX)

find_package(oboe REQUIRED CONFIG)

add_library(whale_dsp SHARED whale_dsp_jni.cpp cpu_pin.cpp)
add_library(oboe_audio_engine SHARED oboe_audio_engine.cpp)

set_target_properties(whale_dsp PROPERTIES OUTPUT_NAME whale_dsp)

foreach(target whale_dsp oboe_audio_engine)
    target_compile_features(${target} PRIVATE cxx_std_17)
    target_compile_options(${target} PRIVATE
        -Wall
        -Wextra
        -Wpedantic
        -Wconversion
        -Wshadow
        -march=armv8-a
        -ffunction-sections
        -fdata-sections
    )
    target_link_options(${target} PRIVATE -Wl,--gc-sections -Wl,-z,max-page-size=16384)
endforeach()
target_include_directories(whale_dsp PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}")
target_link_libraries(oboe_audio_engine PRIVATE oboe::oboe)
