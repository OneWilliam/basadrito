#include "session.hpp"

#include <windows.h>
#include <ncrypt.h>
#include <ncryptprotect.h>
#include <objbase.h>

#include <algorithm>
#include <cstdlib>
#include <filesystem>
#include <fstream>
#include <memory>
#include <stdexcept>
#include <system_error>
#include <string_view>
#include <vector>

namespace fs = std::filesystem;
using CngBuffer = std::unique_ptr<BYTE, decltype(&LocalFree)>;
constexpr DWORD maxBytes = 512 * 1024;

static fs::path sessionFile() {
    const wchar_t* profile = _wgetenv(L"LOCALAPPDATA");
    if (!profile || !*profile) throw std::runtime_error("Local profile unavailable");
    const wchar_t* channel = _wgetenv(L"BASADRITO_DESKTOP_BETA");
    const auto app = channel && std::wstring_view(channel) == L"1" ? L"BasadritoBetaData" : L"Basadrito";
    return fs::path(profile) / app / L"academic-session.cng";
}

int loadProtectedSession(std::uint8_t* output, int capacity) noexcept {
    try {
        const auto file = sessionFile();
        if (!fs::exists(file)) return 0;
        const auto length = fs::file_size(file);
        if (length == 0 || length > maxBytes || capacity <= 0 || output == nullptr) return -1;
        std::vector<BYTE> encrypted(static_cast<size_t>(length));
        std::ifstream input(file, std::ios::binary);
        input.exceptions(std::ios::badbit | std::ios::failbit);
        input.read(reinterpret_cast<char*>(encrypted.data()), static_cast<std::streamsize>(length));
        BYTE* plain = nullptr;
        DWORD plainSize = 0;
        const auto status = NCryptUnprotectSecret(nullptr, NCRYPT_SILENT_FLAG, encrypted.data(),
            static_cast<DWORD>(encrypted.size()), nullptr, nullptr, &plain, &plainSize);
        const CngBuffer memory(plain, LocalFree);
        if (status != ERROR_SUCCESS || plain == nullptr || plainSize == 0) return -1;
        const bool fits = plainSize <= static_cast<DWORD>(capacity);
        if (fits) std::copy_n(plain, plainSize, output);
        SecureZeroMemory(plain, plainSize);
        return fits ? static_cast<int>(plainSize) : -1;
    } catch (const std::exception&) {
        return -1;
    }
}

int saveProtectedSession(const std::uint8_t* input, int length, int (*isCurrent)(void*), void* context) noexcept {
    try {
        if (!input || length <= 0 || static_cast<DWORD>(length) > maxBytes || !isCurrent) return -1;
        NCRYPT_DESCRIPTOR_HANDLE descriptor = nullptr;
        if (NCryptCreateProtectionDescriptor(L"LOCAL=user", 0, &descriptor) != ERROR_SUCCESS) return -1;
        BYTE* encrypted = nullptr;
        DWORD size = 0;
        const auto status = NCryptProtectSecret(descriptor, NCRYPT_SILENT_FLAG, input,
            static_cast<DWORD>(length), nullptr, nullptr, &encrypted, &size);
        NCryptCloseProtectionDescriptor(descriptor);
        const CngBuffer memory(encrypted, LocalFree);
        if (status != ERROR_SUCCESS || encrypted == nullptr || size == 0 || size > maxBytes) return -1;

        const auto target = sessionFile();
        fs::create_directories(target.parent_path());
        GUID guid{};
        if (FAILED(CoCreateGuid(&guid))) return -1;
        wchar_t name[39]{};
        StringFromGUID2(guid, name, 39);
        struct Temporary {
            fs::path path;
            ~Temporary() {
                std::error_code ignored;
                fs::remove(path, ignored);
            }
        } temporary{target.parent_path() / (std::wstring(L"session-") + name + L".tmp")};
        {
            std::ofstream stream(temporary.path, std::ios::binary | std::ios::trunc);
            stream.exceptions(std::ios::badbit | std::ios::failbit);
            stream.write(reinterpret_cast<const char*>(encrypted), size);
            stream.close();
        }
        if (isCurrent(context) == 0) return 1;
        return MoveFileExW(temporary.path.c_str(), target.c_str(), MOVEFILE_REPLACE_EXISTING | MOVEFILE_WRITE_THROUGH) ? 0 : -1;
    } catch (const std::exception&) {
        return -1;
    }
}

int clearProtectedSession() noexcept {
    try {
        fs::remove(sessionFile());
        return 0;
    } catch (const std::exception&) {
        return -1;
    }
}
