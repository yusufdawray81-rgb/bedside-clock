# Builds whisper.cpp (pinned release) plus Edity's small JNI bridge.
cmake_minimum_required(VERSION 3.22)
project(edity_whisper C CXX)

include(FetchContent)

# Debug APKs still need fast speech-to-text: always optimise the native code.
set(CMAKE_BUILD_TYPE Release CACHE STRING "" FORCE)

set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
if(ANDROID_ABI STREQUAL "arm64-v8a")
  # Every arm64 phone from the last several years (including the Honor 200 Lite) has these.
  set(GGML_CPU_ARM_ARCH "armv8.2-a+fp16+dotprod" CACHE STRING "" FORCE)
endif()

if(ANDROID_ABI STREQUAL "x86_64")
  # Only for the CI emulator, whose virtual CPU doesn't promise these.
  foreach(feature AVX AVX2 FMA F16C BMI2)
    set(GGML_${feature} OFF CACHE BOOL "" FORCE)
  endforeach()
endif()

if(EDITY_WHISPER_SOURCE)
  # Local checkout, used for quick host builds.
  FetchContent_Declare(whisper SOURCE_DIR ${EDITY_WHISPER_SOURCE})
else()
  FetchContent_Declare(
    whisper
    URL https://github.com/ggml-org/whisper.cpp/archive/refs/tags/v1.9.6.tar.gz
  )
endif()
FetchContent_MakeAvailable(whisper)

add_library(edity_whisper SHARED edity_whisper.c)
target_link_libraries(edity_whisper PRIVATE whisper)
if(ANDROID)
  find_library(LOG_LIB log)
  target_link_libraries(edity_whisper PRIVATE ${LOG_LIB})
  target_compile_options(edity_whisper PRIVATE -O3)
endif()
