cmake_minimum_required(VERSION 3.22.1)

project(bfpty C)

add_library(bfpty SHARED pty.c)

find_library(log-lib log)
target_link_libraries(bfpty ${log-lib})
