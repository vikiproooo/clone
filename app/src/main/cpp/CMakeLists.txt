cmake_minimum_required(VERSION 3.22.1)

project(clone LANGUAGES CXX)

add_library(clone SHARED
        native-lib.cpp)

target_compile_features(clone PRIVATE cxx_std_17)

find_library(log-lib log)
target_link_libraries(clone ${log-lib})
