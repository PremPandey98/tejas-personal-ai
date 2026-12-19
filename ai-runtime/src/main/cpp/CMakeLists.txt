cmake_minimum_required(VERSION 3.22.1)
project(tejas_llama LANGUAGES C CXX)

include(FetchContent)

# Pinned upstream ggml-org/llama.cpp v1.1.1 (verified in Task 5.1 benchmark).
set(TEJAS_LLAMA_TAG "v1.1.1")
set(TEJAS_LLAMA_COMMIT "1579b02545274244eb159d204218d8dfab37baf0")
set(TEJAS_LLAMA_TARBALL_SHA256 "4dbb399c78926173db017bf6305c2293193d6701def327ecb886790ec8016862")

# CPU-only Android ARM64 configuration with KleidiAI enabled and all GPU backends disabled.
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_CURL OFF CACHE BOOL "" FORCE)

set(GGML_CPU ON CACHE BOOL "" FORCE)
set(GGML_CPU_KLEIDIAI ON CACHE BOOL "" FORCE)
set(GGML_CPU_REPACK ON CACHE BOOL "" FORCE)
set(GGML_CPU_ARM_ARCH "armv8.2-a+dotprod+i8mm+fp16" CACHE STRING "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_OPENCL OFF CACHE BOOL "" FORCE)
set(GGML_VULKAN OFF CACHE BOOL "" FORCE)
set(GGML_CUDA OFF CACHE BOOL "" FORCE)
set(GGML_METAL OFF CACHE BOOL "" FORCE)
set(GGML_RPC OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)

FetchContent_Declare(
    llama_cpp
    URL "https://github.com/ggml-org/llama.cpp/archive/${TEJAS_LLAMA_COMMIT}.tar.gz"
    URL_HASH SHA256=${TEJAS_LLAMA_TARBALL_SHA256}
    DOWNLOAD_EXTRACT_TIMESTAMP TRUE
)
FetchContent_MakeAvailable(llama_cpp)

add_library(tejas_llama SHARED
    tejas_llama_engine.cpp
    tejas_llama_jni.cpp
)

target_compile_features(tejas_llama PRIVATE cxx_std_17)

target_compile_definitions(tejas_llama PRIVATE
    TEJAS_KLEIDIAI_ENABLED=$<BOOL:${GGML_CPU_KLEIDIAI}>
    TEJAS_LLAMA_VERSION="${TEJAS_LLAMA_TAG}-${TEJAS_LLAMA_COMMIT}"
)

target_compile_options(tejas_llama PRIVATE
    -fvisibility=hidden
    -Wall
    -Wextra
)

target_link_libraries(tejas_llama PRIVATE
    llama
    android
    log
)

