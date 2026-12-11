#pragma once

#include <windows.h>
#include <commctrl.h>
#include <shellapi.h>
#include <cstdlib>
#include <filesystem>
#include <stdexcept>
#include <string_view>
#include <thread>

class WindowHost {
    static constexpr UINT TrayMessage = WM_APP + 11;
    static constexpr UINT ActivateMessage = WM_APP + 12;
    static constexpr UINT_PTR SubclassId = 1;

    HWND window;
    NOTIFYICONDATAW tray{};
    HANDLE stopEvent = nullptr;
    std::jthread watcher;
    bool trayAvailable = false;
    bool stay = true;
    bool forceExit = false;

    static bool beta() {
        const auto value = _wgetenv(L"BASADRITO_DESKTOP_BETA");
        return value && std::wstring_view(value) == L"1";
    }

    static const wchar_t* preferences() {
        return beta() ? L"Software\\Basadrito\\Beta" : L"Software\\Basadrito\\Desktop";
    }

    void show() const {
        ShowWindow(window, SW_RESTORE);
        SetForegroundWindow(window);
    }

    void watch(const std::filesystem::path& marker) {
        const auto change = FindFirstChangeNotificationW(marker.parent_path().c_str(), FALSE, FILE_NOTIFY_CHANGE_FILE_NAME);
        if (change == INVALID_HANDLE_VALUE) return;
        const HANDLE events[] = {stopEvent, change};
        do {
            if (DeleteFileW(marker.c_str())) PostMessageW(window, ActivateMessage, 0, 0);
            if (WaitForMultipleObjects(2, events, FALSE, INFINITE) != WAIT_OBJECT_0 + 1) break;
        } while (FindNextChangeNotification(change));
        FindCloseChangeNotification(change);
    }

    void menu() {
        const auto menu = CreatePopupMenu();
        if (!menu) return;
        AppendMenuW(menu, MF_STRING, 1, L"Abrir Basadrito");
        AppendMenuW(menu, MF_STRING, 2, L"Salir");
        POINT cursor{};
        GetCursorPos(&cursor);
        SetForegroundWindow(window);
        const auto selected = TrackPopupMenu(menu, TPM_RIGHTBUTTON | TPM_RETURNCMD, cursor.x, cursor.y, 0, window, nullptr);
        DestroyMenu(menu);
        if (selected == 1) show();
        if (selected == 2) {
            forceExit = true;
            PostMessageW(window, WM_CLOSE, 0, 0);
        }
    }

    static LRESULT CALLBACK message(HWND hwnd, UINT message, WPARAM w, LPARAM l, UINT_PTR id, DWORD_PTR ref) {
        auto& host = *reinterpret_cast<WindowHost*>(ref);
        if (message == WM_CLOSE && host.stay && host.trayAvailable && !host.forceExit) {
            ShowWindow(hwnd, SW_HIDE);
            return 0;
        }
        if (message == ActivateMessage) {
            host.show();
            return 0;
        }
        if (message == TrayMessage) {
            if (l == WM_LBUTTONUP) host.show();
            if (l == WM_RBUTTONUP) host.menu();
            return 0;
        }
        if (message == WM_NCDESTROY) {
            RemoveWindowSubclass(hwnd, WindowHost::message, id);
            if (host.trayAvailable) {
                Shell_NotifyIconW(NIM_DELETE, &host.tray);
                host.trayAvailable = false;
            }
        }
        return DefSubclassProc(hwnd, message, w, l);
    }

public:
    explicit WindowHost(HWND hwnd) : window(hwnd) {
        DWORD value = 1;
        DWORD size = sizeof value;
        RegGetValueW(HKEY_CURRENT_USER, preferences(), L"StayInTray", RRF_RT_REG_DWORD, nullptr, &value, &size);
        stay = value != 0;
        if (!SetWindowSubclass(hwnd, message, SubclassId, reinterpret_cast<DWORD_PTR>(this))) {
            throw std::runtime_error("No se pudo conectar la ventana nativa");
        }
        tray.cbSize = sizeof tray;
        tray.hWnd = window;
        tray.uID = 1;
        tray.uFlags = NIF_ICON | NIF_MESSAGE | NIF_TIP;
        tray.hIcon = LoadIconW(GetModuleHandleW(nullptr), MAKEINTRESOURCEW(1));
        tray.uCallbackMessage = TrayMessage;
        wcscpy_s(tray.szTip, beta() ? L"Basadrito Beta" : L"Basadrito");
        if (tray.hIcon) trayAvailable = Shell_NotifyIconW(NIM_ADD, &tray);
        const auto activation = _wgetenv(L"BASADRITO_ACTIVATION_FILE");
        if (activation && *activation) {
            stopEvent = CreateEventW(nullptr, TRUE, FALSE, nullptr);
            if (stopEvent) watcher = std::jthread([this, marker = std::filesystem::path(activation)] { watch(marker); });
        }
    }

    ~WindowHost() {
        if (stopEvent) {
            SetEvent(stopEvent);
            if (watcher.joinable()) watcher.join();
            CloseHandle(stopEvent);
        }
        if (trayAvailable) Shell_NotifyIconW(NIM_DELETE, &tray);
        if (IsWindow(window)) RemoveWindowSubclass(window, message, SubclassId);
    }

    bool staysInTray() const { return stay; }

    bool setStaysInTray(bool enabled) {
        const DWORD value = enabled ? 1 : 0;
        if (RegSetKeyValueW(HKEY_CURRENT_USER, preferences(), L"StayInTray", REG_DWORD, &value, sizeof value) != ERROR_SUCCESS) return false;
        stay = enabled;
        return true;
    }
};