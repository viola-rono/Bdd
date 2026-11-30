cmake_minimum_required(VERSION 3.22.1)
project(telefam_core LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

set(TELEFAM_ENGINE_SOURCES
    cpp/telefam_crypto.cpp
    cpp/telefam_fingerprint.cpp
    cpp/telefam_ratelimit.cpp
    cpp/telefam_auth_engine.cpp
    cpp/telefam_chat_engine.cpp
    cpp/telefam_c_api.cpp
)

add_compile_options(
    -O3
    -fvisibility=hidden
    -ffunction-sections
    -fdata-sections
    -fno-rtti
    -Wall
    -Wextra
    -Werror
)

if(ANDROID)
    add_library(telefam_core SHARED
        ${TELEFAM_ENGINE_SOURCES}
        cpp/telefam_jni.cpp
    )
    target_include_directories(telefam_core PRIVATE include cpp)
    target_link_options(telefam_core PRIVATE
        -Wl,--gc-sections
        -Wl,--strip-all
        -Wl,-z,relro,-z,now
    )
    find_library(log-lib log)
    target_link_libraries(telefam_core ${log-lib})
else()
    add_library(telefam_engine SHARED ${TELEFAM_ENGINE_SOURCES})
    target_include_directories(telefam_engine PUBLIC include PRIVATE cpp)
    target_link_options(telefam_engine PRIVATE
        -Wl,--gc-sections
        -Wl,-z,relro,-z,now
    )
endif()
