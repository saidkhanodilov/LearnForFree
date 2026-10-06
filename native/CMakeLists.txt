cmake_minimum_required(VERSION 3.16)
project(lff_native CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_EXPORT_COMPILE_COMMANDS ON)  # lets editors find the C++17 settings
if(NOT CMAKE_BUILD_TYPE)
  set(CMAKE_BUILD_TYPE Release)
endif()

add_library(lff_inspector STATIC src/inspector.cpp)
target_compile_options(lff_inspector PRIVATE -Wall -Wextra -Wpedantic)

add_executable(lff-inspect src/main.cpp)
target_link_libraries(lff-inspect PRIVATE lff_inspector)

enable_testing()
add_executable(inspector_test tests/inspector_test.cpp)
target_link_libraries(inspector_test PRIVATE lff_inspector)
add_test(NAME inspector_test COMMAND inspector_test)
