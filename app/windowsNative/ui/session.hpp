#pragma once

#include <cstdint>

int loadProtectedSession(std::uint8_t* output, int capacity) noexcept;
int saveProtectedSession(const std::uint8_t* input, int length, int (*isCurrent)(void*), void* context) noexcept;
int clearProtectedSession() noexcept;
