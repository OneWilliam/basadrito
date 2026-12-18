#include <windows.h>
#include <objbase.h>
#include <shellapi.h>
#include <shlobj.h>
#include <wrl/client.h>
#include <Velopack.hpp>

#include <filesystem>
#include <fstream>
#include <iterator>
#include <memory>
#include <stdexcept>
#include <string>
#include <system_error>
#include <thread>

namespace fs = std::filesystem;
using Handle = std::unique_ptr<void, decltype(&CloseHandle)>;

static void checkWin32(bool condition, const char* operation) {
    if (!condition) throw std::system_error(GetLastError(), std::system_category(), operation);
}

static void log(const std::exception& error) {
    OutputDebugStringA(error.what());
    OutputDebugStringA("\n");
}

static std::string readText(const fs::path& file) {
    std::ifstream input(file, std::ios::binary);
    return {std::istreambuf_iterator<char>(input), {}};
}

static std::string trimmed(std::string value) {
    while (!value.empty() && (value.back() == '\r' || value.back() == '\n' || value.back() == ' ')) value.pop_back();
    return value;
}

static std::wstring quote(const std::wstring_view value) {
    std::wstring result(1, L'"');
    size_t backslashes = 0;
    for (const auto character : value) {
        if (character == L'\\') {
            ++backslashes;
            continue;
        }
        result.append(backslashes, L'\\');
        if (character == L'"') result.append(backslashes + 1, L'\\');
        backslashes = 0;
        result += character;
    }
    result.append(backslashes * 2, L'\\');
    result += L'"';
    return result;
}

static Handle startApp(const fs::path& executable) {
    int count = 0;
    const std::unique_ptr<wchar_t*, decltype(&LocalFree)> args(
        CommandLineToArgvW(GetCommandLineW(), &count), LocalFree);
    checkWin32(static_cast<bool>(args), "Read launcher arguments");
    auto command = quote(executable.native());
    for (int index = 1; index < count; ++index) {
        const std::wstring_view argument(args.get()[index]);
        if (argument != L"--veloapp-first-run") command += L" " + quote(argument);
    }
    STARTUPINFOW startup{};
    startup.cb = sizeof startup;
    PROCESS_INFORMATION process{};
    checkWin32(CreateProcessW(executable.c_str(), command.data(), nullptr, nullptr, FALSE, 0, nullptr,
        executable.parent_path().c_str(), &startup, &process), "Start Basadrito");
    CloseHandle(process.hThread);
    return Handle(process.hProcess, CloseHandle);
}

struct SessionDirectory {
    const fs::path path;

    SessionDirectory() : path(create()) {}
    ~SessionDirectory() {
        std::error_code ignored;
        fs::remove_all(path, ignored);
    }

private:
    static fs::path create() {
        GUID guid{};
        if (FAILED(CoCreateGuid(&guid))) throw std::runtime_error("Create launcher session id");
        wchar_t name[39]{};
        StringFromGUID2(guid, name, 39);
        const auto folder = fs::temp_directory_path() / (std::wstring(L"basadrito-desktop-") + name);
        if (!fs::create_directory(folder)) throw std::runtime_error("Create launcher session directory");
        return folder;
    }
};

static std::unique_ptr<Velopack::UpdateManager> createUpdateManager(const fs::path& root, bool beta) {
    if (!fs::is_regular_file(root / L"sq.version")) return nullptr;
    auto repository = readText(root / L"release-repository.txt");
    const auto last = repository.find_last_not_of(" \t\r\n");
    if (last == std::string::npos) throw std::runtime_error("Missing release repository");
    repository.resize(last + 1);
    const auto url = "https://github.com/" + repository;
    if (beta) {
        return std::make_unique<Velopack::UpdateManager>(std::make_unique<Velopack::GithubSource>(url, "", true));
    }
    return std::make_unique<Velopack::UpdateManager>(std::make_unique<Velopack::HttpSource>(url + "/releases/latest/download"));
}

struct DownloadProgress {
    fs::path path;
    std::string id;
};

static void reportProgress(void* context, size_t percent) noexcept {
    try {
        const auto& progress = *static_cast<DownloadProgress*>(context);
        std::ofstream output(progress.path, std::ios::binary | std::ios::trunc);
        output << progress.id << '\n' << percent << '\n';
    } catch (const std::exception& error) {
        log(error);
    }
}

static std::string prepareUpdate(Velopack::UpdateManager& manager, DownloadProgress& progress) {
    try {
        if (const auto pending = manager.UpdatePendingRestart()) return "ready:" + pending->Version;
        const auto update = manager.CheckForUpdates();
        if (!update) return "current";
        reportProgress(&progress, 0);
        manager.DownloadUpdates(*update, reportProgress, &progress);
        return "ready:" + update->TargetFullRelease.Version;
    } catch (const std::exception& error) {
        log(error);
        return "error";
    }
}

static void serveUpdates(Velopack::UpdateManager& manager, const fs::path& directory, HANDLE app) {
    const auto request = directory / L"request";
    const auto response = directory / L"response";
    const auto temporary = directory / L"response.tmp";
    std::string status;
    while (WaitForSingleObject(app, 500) == WAIT_TIMEOUT) {
        auto id = readText(request);
        if (id.empty()) continue;
        std::error_code ignored;
        fs::remove(request, ignored);
        if (id.size() != 36 || id.find_first_not_of("0123456789abcdefABCDEF-") != std::string::npos) continue;
        DownloadProgress progress{directory / L"progress", id};
        if (!status.starts_with("ready:")) status = prepareUpdate(manager, progress);
        {
            std::ofstream output(temporary, std::ios::binary | std::ios::trunc);
            output.exceptions(std::ios::failbit | std::ios::badbit);
            output << id << '\n' << status;
        }
        checkWin32(MoveFileExW(temporary.c_str(), response.c_str(), MOVEFILE_REPLACE_EXISTING),
            "Publish update status");
    }
    if (const auto pending = manager.UpdatePendingRestart()) {
        const auto requested = trimmed(readText(directory / L"restart"));
        const bool restart = !requested.empty() && requested == trimmed(pending->Version);
        manager.WaitExitThenApplyUpdates(*pending, true, restart);
    }
}

// Solo se modifica el icono de los accesos propios instalados por Velopack.
static void syncShortcutIcon(const fs::path& executable, bool beta, bool red) {
    using Microsoft::WRL::ComPtr;
    const auto filename = beta ? L"Basadrito Beta.lnk" : L"Basadrito.lnk";
    for (const auto folder : {CSIDL_DESKTOPDIRECTORY, CSIDL_PROGRAMS}) {
        wchar_t location[MAX_PATH]{};
        if (FAILED(SHGetFolderPathW(nullptr, folder, nullptr, SHGFP_TYPE_CURRENT, location))) continue;
        const auto shortcut = fs::path(location) / filename;
        std::error_code ec;
        if (!fs::is_regular_file(shortcut, ec) || fs::is_symlink(shortcut, ec)) continue;
        ComPtr<IShellLinkW> link;
        ComPtr<IPersistFile> file;
        if (FAILED(CoCreateInstance(CLSID_ShellLink, nullptr, CLSCTX_INPROC_SERVER, IID_PPV_ARGS(&link))) ||
            FAILED(link.As(&file)) || FAILED(file->Load(shortcut.c_str(), STGM_READWRITE))) continue;
        wchar_t target[MAX_PATH]{}, icon[MAX_PATH]{};
        int index = 0;
        if (FAILED(link->GetPath(target, MAX_PATH, nullptr, SLGP_RAWPATH)) ||
            _wcsicmp(target, executable.c_str()) ||
            FAILED(link->GetIconLocation(icon, MAX_PATH, &index)) ||
            _wcsicmp(icon, executable.c_str()) || (index != 0 && index != -2)) continue;
        const int desired = red ? -2 : 0;
        if (index != desired && SUCCEEDED(link->SetIconLocation(executable.c_str(), desired)) &&
            SUCCEEDED(file->Save(shortcut.c_str(), TRUE))) {
            SHChangeNotify(SHCNE_UPDATEITEM, SHCNF_PATHW, shortcut.c_str(), nullptr);
        }
    }
}

static int run() {
    Velopack::VelopackApp::Build().SetAutoApplyOnStartup(false).Run();

    std::wstring executable(32768, L'\0');
    const auto length = GetModuleFileNameW(nullptr, executable.data(), static_cast<DWORD>(executable.size()));
    checkWin32(length != 0 && length < executable.size(), "Locate launcher");
    executable.resize(length);
    const auto root = fs::path(executable).parent_path();
    const bool beta = fs::exists(root / L"beta.channel");
    const std::wstring id = beta ? L"Local\\BasadritoBeta" : L"Local\\BasadritoDesktop";
    const Handle activation(CreateEventW(nullptr, FALSE, FALSE, (id + L".Activate").c_str()), CloseHandle);
    checkWin32(static_cast<bool>(activation), "Open activation event");
    const Handle instance(CreateMutexW(nullptr, FALSE, (id + L".Instance").c_str()), CloseHandle);
    checkWin32(static_cast<bool>(instance), "Open instance mutex");
    switch (WaitForSingleObject(instance.get(), 0)) {
        case WAIT_TIMEOUT: {
            // Una actualización relanza el lanzador mientras el proceso anterior termina de salir.
            // Se espera unos segundos a que libere la instancia antes de avisarle y salir.
            if (WaitForSingleObject(instance.get(), 4000) == WAIT_OBJECT_0) break;
            return SetEvent(activation.get()) ? 0 : 1;
        }
        case WAIT_OBJECT_0:
        case WAIT_ABANDONED: break;
        default: checkWin32(false, "Check existing instance");
    }

    const SessionDirectory session;
    const auto marker = session.path / L"activate";
    checkWin32(SetEnvironmentVariableW(L"BASADRITO_ACTIVATION_FILE", marker.c_str()), "Set activation path");
    checkWin32(SetEnvironmentVariableW(L"BASADRITO_DESKTOP_BETA", beta ? L"1" : L"0"), "Set app channel");

    std::unique_ptr<Velopack::UpdateManager> manager;
    try {
        manager = createUpdateManager(root, beta);
        if (manager) {
            auto version = manager->GetCurrentVersion();
            if (!version.empty() && version.back() == '\0') version.pop_back();
            const std::wstring wideVersion(version.begin(), version.end());
            checkWin32(SetEnvironmentVariableW(L"BASADRITO_UPDATE_DIRECTORY", session.path.c_str()),
                "Set update path");
            checkWin32(SetEnvironmentVariableW(L"BASADRITO_UPDATE_VERSION", wideVersion.c_str()),
                "Set update version");
        }
    } catch (const std::exception& error) {
        log(error);
        manager.reset();
    }

    const auto app = startApp(root / L"desktop" / L"Basadrito.exe");
    std::jthread updater;
    if (manager) {
        updater = std::jthread([&] {
            try { serveUpdates(*manager, session.path, app.get()); }
            catch (const std::exception& error) { log(error); }
        });
    }
    const HANDLE waiting[] = {app.get(), activation.get()};
    DWORD result;
    while ((result = WaitForMultipleObjects(2, waiting, FALSE, INFINITE)) == WAIT_OBJECT_0 + 1) {
        const auto signal = CreateFileW(marker.c_str(), GENERIC_WRITE,
            FILE_SHARE_READ | FILE_SHARE_WRITE | FILE_SHARE_DELETE, nullptr, OPEN_ALWAYS,
            FILE_ATTRIBUTE_NORMAL, nullptr);
        if (signal != INVALID_HANDLE_VALUE) CloseHandle(signal);
    }
    checkWin32(result == WAIT_OBJECT_0, "Wait for Basadrito");
    DWORD exitCode = 1;
    checkWin32(GetExitCodeProcess(app.get(), &exitCode), "Read Basadrito exit code");
    if (updater.joinable()) updater.join();
    if (manager) {
        const auto choice = readText(session.path / L"icon");
        if ((choice == "red" || choice == "black") && SUCCEEDED(CoInitializeEx(nullptr, COINIT_APARTMENTTHREADED))) {
            syncShortcutIcon(executable, beta, choice == "red");
            CoUninitialize();
        }
    }
    ReleaseMutex(instance.get());
    return static_cast<int>(exitCode);
}

int WINAPI wWinMain(HINSTANCE, HINSTANCE, PWSTR, int) {
    try {
        return run();
    } catch (const std::exception& error) {
        log(error);
        return 1;
    }
}
