#pragma once

#include <windows.h>
#include <objbase.h>

#include <chrono>
#include <filesystem>
#include <fstream>
#include <string>
#include <stdexcept>
#include <thread>

inline std::wstring checkLocalUpdate(const std::filesystem::path& directory) {
    namespace fs = std::filesystem;
    GUID request{};
    if (FAILED(CoCreateGuid(&request))) throw std::runtime_error("No se pudo iniciar la consulta");
    wchar_t guid[39]{};
    if (StringFromGUID2(request, guid, 39) != 39) throw std::runtime_error("Consulta de actualización incompleta");
    std::string id(36, char{});
    if (WideCharToMultiByte(CP_UTF8, WC_ERR_INVALID_CHARS, guid + 1, 36, id.data(), 36, nullptr, nullptr) != 36) {
        throw std::runtime_error("Identificador de actualización inválido");
    }
    const auto temporary = directory / L"request.tmp";
    const auto marker = directory / L"request";
    {
        std::ofstream output(temporary, std::ios::binary | std::ios::trunc);
        output.exceptions(std::ios::badbit | std::ios::failbit);
        output << id;
        output.close();
    }
    if (!MoveFileExW(temporary.c_str(), marker.c_str(), MOVEFILE_REPLACE_EXISTING)) {
        throw std::runtime_error("No se pudo avisar al actualizador");
    }

    const auto deadline = std::chrono::steady_clock::now() + std::chrono::minutes(5);
    while (fs::is_directory(directory) && std::chrono::steady_clock::now() < deadline) {
        std::ifstream response(directory / L"response");
        std::string token, result;
        if (std::getline(response, token) && token == id && std::getline(response, result)) {
            if (result == "current") return L"Tienes la última versión.";
            if (result.starts_with("ready:")) {
                const std::string version = result.substr(6);
                return L"Versión " + std::wstring(version.begin(), version.end()) +
                    L" lista. Sal de Basadrito para instalarla.";
            }
            break;
        }
        std::this_thread::sleep_for(std::chrono::milliseconds(500));
    }
    return L"No se pudieron consultar las actualizaciones.";
}