#include "accounts.hpp"
#include "session.hpp"
#include "window_host.hpp"

#include <windows.h>
#include <appmodel.h>
#include <microsoft.ui.xaml.window.h>
#include <WindowsAppSDK-VersionInfo.h>
#include <memory>
#include <stdexcept>
#include <string>
#include <winrt/Windows.Data.Json.h>
#include <winrt/Windows.Foundation.h>
#include <winrt/Windows.Foundation.Collections.h>
#include <winrt/Windows.UI.Xaml.Interop.h>
#include <winrt/Microsoft.UI.Windowing.h>
#include <winrt/Microsoft.UI.Xaml.h>
#include <winrt/Microsoft.UI.Xaml.Controls.h>
#include <winrt/Microsoft.UI.Xaml.Controls.Primitives.h>
#include <winrt/Microsoft.UI.Xaml.Markup.h>

extern "C" {
    HRESULT WINAPI MddBootstrapInitialize2(UINT32, PCWSTR, PACKAGE_VERSION, UINT32) noexcept;
    void WINAPI MddBootstrapShutdown() noexcept;
}

using namespace winrt;
using namespace winrt::Microsoft::UI::Xaml;
using namespace winrt::Microsoft::UI::Xaml::Controls;

class WindowsCore {
    using Module = std::unique_ptr<std::remove_pointer_t<HMODULE>, decltype(&FreeLibrary)>;
    using Create = void*(*)(decltype(&loadProtectedSession), decltype(&saveProtectedSession),
        decltype(&clearProtectedSession), decltype(&queryAccounts), decltype(&freeAccountRows));
    using Restore = int(*)(void*);
    using Destroy = void(*)(void*);
    using SignIn = int(*)(void*, const char*, const char*, const char*);
    using Courses = char*(*)(void*);
    using FreeText = void(*)(char*);
    using Contents = char*(*)(void*, int);
    using SignOut = int(*)(void*);

    Module library{LoadLibraryExW(L"basadrito_core.dll", nullptr, LOAD_LIBRARY_SEARCH_APPLICATION_DIR), FreeLibrary};
    Destroy destroy = load<Destroy>("basadrito_destroy");
    Restore recover = load<Restore>("basadrito_restore_session");
    SignIn login = load<SignIn>("basadrito_sign_in");
    Courses courses = load<Courses>("basadrito_get_courses");
    Contents contents = load<Contents>("basadrito_course_contents");
    SignOut logout = load<SignOut>("basadrito_sign_out");
    FreeText freeText = load<FreeText>("basadrito_free_text");
    void* session = load<Create>("basadrito_create")(loadProtectedSession, saveProtectedSession, clearProtectedSession, queryAccounts, freeAccountRows);

    template<typename Function>
    Function load(const char* name) {
        if (!library) throw std::runtime_error("No se pudo abrir el núcleo de Basadrito.");
        const auto address = GetProcAddress(library.get(), name);
        if (!address) throw std::runtime_error("El núcleo y la interfaz de Basadrito tienen versiones distintas.");
        return reinterpret_cast<Function>(address);
    }

public:
    WindowsCore() {
        if (!session) throw std::runtime_error("No se pudo crear una sesión local.");
    }

    ~WindowsCore() {
        if (session) destroy(session);
    }

    bool restore() { return recover(session) == 1; }

    bool signOut() { return logout(session) == 0; }

    Windows::Data::Json::JsonArray getCourseContents(int id) {
        std::unique_ptr<char, FreeText> result(contents(session, id), freeText);
        if (!result) throw std::runtime_error("No se pudo cargar el contenido del curso.");
        return Windows::Data::Json::JsonArray::Parse(to_hstring(result.get()));
    }

    bool signIn(const hstring& username, const hstring& moodlePassword, const hstring& intranetPassword) {
        return login(session, to_string(username).c_str(), to_string(moodlePassword).c_str(),
            to_string(intranetPassword).c_str()) == 0;
    }

    Windows::Data::Json::JsonArray getCourses() {
        std::unique_ptr<char, FreeText> result(courses(session), freeText);
        if (!result) throw std::runtime_error("No se pudieron consultar los cursos.");
        return Windows::Data::Json::JsonArray::Parse(to_hstring(result.get()));
    }
};

static TextBlock text(const hstring& value, double fontSize = 14) {
    TextBlock result;
    result.Text(value);
    result.FontSize(fontSize);
    result.TextWrapping(TextWrapping::Wrap);
    return result;
}

struct App : ApplicationT<App, Markup::IXamlMetadataProvider> {
    Markup::IXamlType GetXamlType(const Windows::UI::Xaml::Interop::TypeName&) { return nullptr; }
    Markup::IXamlType GetXamlType(const hstring&) { return nullptr; }
    com_array<Markup::XmlnsDefinition> GetXmlnsDefinitions() { return {}; }

    void OnLaunched(const LaunchActivatedEventArgs&) {
        window = Window();
        window.Title(L"Basadrito");
        window.AppWindow().Resize({1120, 800});
        core = std::make_shared<WindowsCore>();
        showLogin();
        window.Activate();
        HWND hwnd = nullptr;
        check_hresult(window.as<::IWindowNative>()->get_WindowHandle(&hwnd));
        host = std::make_unique<WindowHost>(hwnd);
        restoreSession();
    }

private:
    Window window{nullptr};
    std::shared_ptr<WindowsCore> core;
    std::unique_ptr<WindowHost> host;
    NavigationView navigation{nullptr};
    bool signingIn = false;

    fire_and_forget restoreSession() {
        apartment_context ui;
        const auto keepAlive = get_strong();
        co_await resume_background();
        const auto restored = core->restore();
        co_await ui;
        if (restored && !signingIn) showShell();
    }

    void showLogin() {
        StackPanel card;
        card.HorizontalAlignment(HorizontalAlignment::Center);
        card.VerticalAlignment(VerticalAlignment::Center);
        card.MaxWidth(400);
        card.Width(400);
        card.Spacing(14);
        card.Children().Append(text(L"Basadrito", 32));
        card.Children().Append(text(L"Accede con tu cuenta de la universidad."));

        TextBox username;
        username.Header(box_value(L"Código universitario"));
        PasswordBox moodle;
        moodle.Header(box_value(L"Contraseña del aula virtual"));
        PasswordBox intranet;
        intranet.Header(box_value(L"Contraseña de Intranet (opcional si coincide)"));
        Button signIn;
        signIn.Content(box_value(L"Iniciar sesión"));
        TextBlock status = text(L"");
        signIn.Click([this, username, moodle, intranet, signIn, status](auto&&, auto&&) {
            attemptSignIn(username.Text(), moodle, intranet, signIn, status);
        });

        card.Children().Append(username);
        card.Children().Append(moodle);
        card.Children().Append(intranet);
        card.Children().Append(signIn);
        card.Children().Append(status);
        window.Content(card);
    }

    fire_and_forget attemptSignIn(hstring username, PasswordBox moodle, PasswordBox intranet,
        Button action, TextBlock status) {
        if (username.empty() || moodle.Password().empty()) {
            status.Text(L"Completa el código y la contraseña del aula virtual.");
            co_return;
        }
        apartment_context ui;
        auto credentials = moodle.Password();
        auto intranetCredentials = intranet.Password();
        const auto keepAlive = get_strong();
        signingIn = true;
        action.IsEnabled(false);
        status.Text(L"Comprobando acceso…");
        co_await resume_background();
        bool success = false;
        try { success = core->signIn(username, credentials, intranetCredentials); }
        catch (const std::exception&) {}
        co_await ui;
        signingIn = false;
        action.IsEnabled(true);
        if (!success) {
            status.Text(L"No se pudo iniciar sesión. Comprueba tus credenciales y tu conexión.");
            co_return;
        }
        moodle.Password(L"");
        intranet.Password(L"");
        showShell();
    }

    void showShell() {
        navigation = NavigationView();
        navigation.IsBackButtonVisible(NavigationViewBackButtonVisible::Collapsed);
        navigation.IsSettingsVisible(true);
        navigation.PaneTitle(L"Basadrito");
        NavigationViewItem courses;
        courses.Content(box_value(L"Cursos"));
        courses.Icon(SymbolIcon(Symbol::Library));
        navigation.MenuItems().Append(courses);
        navigation.SelectionChanged([this](const auto&, const NavigationViewSelectionChangedEventArgs& args) {
            if (args.IsSettingsSelected()) showSettings();
            else showCourses();
        });
        window.Content(navigation);
        navigation.SelectedItem(courses);
    }

    void showSettings() {
        StackPanel page;
        page.Margin({32, 24, 32, 24});
        page.Spacing(16);
        page.Children().Append(text(L"Ajustes", 28));
        ToggleSwitch tray;
        tray.Header(box_value(L"Mantener en la bandeja al cerrar"));
        tray.IsOn(host->staysInTray());
        const TextBlock status = text(L"");
        tray.Toggled([this, status](const auto& sender, const auto&) {
            const auto toggle = sender.template as<ToggleSwitch>();
            if (!host->setStaysInTray(toggle.IsOn())) status.Text(L"No se pudo guardar la preferencia de bandeja.");
        });
        page.Children().Append(tray);
        Button signOut;
        signOut.Content(box_value(L"Cerrar sesión"));
        signOut.Click([this, signOut, status](auto&&, auto&&) { endSession(signOut, status); });
        page.Children().Append(signOut);
        page.Children().Append(status);
        navigation.Content(page);
    }

    fire_and_forget endSession(Button action, TextBlock status) {
        const auto keepAlive = get_strong();
        apartment_context ui;
        action.IsEnabled(false);
        co_await resume_background();
        const auto closed = core->signOut();
        co_await ui;
        if (closed) {
            navigation = nullptr;
            showLogin();
        } else {
            action.IsEnabled(true);
            status.Text(L"No se pudo cerrar la sesión.");
        }
    }

    void showCourse(int id, const hstring& title) {
        StackPanel cards;
        cards.Margin({32, 24, 32, 24});
        cards.Spacing(12);
        Button back;
        back.Content(box_value(L"Volver a cursos"));
        back.Click([this](auto&&, auto&&) { showCourses(); });
        cards.Children().Append(back);
        cards.Children().Append(text(title, 28));
        TextBlock status = text(L"Cargando contenido…");
        cards.Children().Append(status);
        ScrollViewer page;
        page.Content(cards);
        navigation.Content(page);
        loadCourse(id, cards, status);
    }

    fire_and_forget loadCourse(int id, StackPanel panel, TextBlock status) {
        const auto keepAlive = get_strong();
        apartment_context ui;
        co_await resume_background();
        Windows::Data::Json::JsonArray sections{nullptr};
        try { sections = core->getCourseContents(id); }
        catch (const std::exception&) {}
        co_await ui;
        if (!sections) {
            status.Text(L"No se pudo cargar el contenido del curso.");
            co_return;
        }
        status.Text(sections.Size() == 0 ? L"No hay contenido publicado." : L"");
        for (const auto& value : sections) {
            const auto section = value.GetObject();
            panel.Children().Append(text(section.GetNamedString(L"name"), 20));
            for (const auto& entry : section.GetNamedArray(L"modules")) {
                panel.Children().Append(text(entry.GetObject().GetNamedString(L"name"), 15));
            }
        }
    }

    void showCourses() {
        StackPanel cards;
        cards.Margin({32, 24, 32, 24});
        cards.Spacing(12);
        cards.Children().Append(text(L"Cursos", 28));
        ListView courses;
        courses.IsItemClickEnabled(true);
        courses.ItemClick([this](const auto&, const ItemClickEventArgs& args) {
            const auto item = args.ClickedItem().as<ListViewItem>();
            showCourse(unbox_value<int>(item.Tag()), unbox_value<hstring>(item.Content()));
        });
        TextBlock status = text(L"");
        Button refresh;
        refresh.Content(box_value(L"Actualizar cursos"));
        refresh.Click([this, courses, refresh, status](auto&&, auto&&) {
            loadCourses(courses, refresh, status);
        });
        cards.Children().Append(refresh);
        cards.Children().Append(status);
        cards.Children().Append(courses);
        ScrollViewer page;
        page.Content(cards);
        navigation.Content(page);
        loadCourses(courses, refresh, status);
    }

    fire_and_forget loadCourses(ListView list, Button action, TextBlock status) {
        apartment_context ui;
        const auto keepAlive = get_strong();
        action.IsEnabled(false);
        status.Text(L"Cargando cursos…");
        co_await resume_background();
        Windows::Data::Json::JsonArray courses{nullptr};
        try { courses = core->getCourses(); }
        catch (const std::exception&) {}
        co_await ui;
        action.IsEnabled(true);
        if (!courses) {
            status.Text(L"No se pudieron cargar los cursos. Puedes reintentar.");
            co_return;
        }
        list.Items().Clear();
        for (const auto& course : courses) {
            const auto item = course.GetObject();
            ListViewItem row;
            row.Content(box_value(item.GetNamedString(L"name")));
            row.Tag(box_value(static_cast<int>(item.GetNamedNumber(L"id"))));
            list.Items().Append(row);
        }
        status.Text(courses.Size() == 0 ? L"No tienes cursos disponibles." : L"");
    }
};

int WINAPI wWinMain(HINSTANCE, HINSTANCE, PWSTR, int) {
    try {
        init_apartment(apartment_type::single_threaded);
        constexpr UINT32 sdkFamily = WINDOWSAPPSDK_RELEASE_MAJORMINOR;
        constexpr UINT32 onPackageIdentityNoOp = 0x0010;
        check_hresult(MddBootstrapInitialize2(sdkFamily, L"", PACKAGE_VERSION{}, onPackageIdentityNoOp));
        Application::Start([](const auto&) { make<App>(); });
        MddBootstrapShutdown();
        return 0;
    } catch (const hresult_error& error) {
        MessageBoxW(nullptr, error.message().c_str(), L"Basadrito para Windows", MB_OK | MB_ICONERROR);
    } catch (const std::exception& error) {
        MessageBoxW(nullptr, to_hstring(error.what()).c_str(), L"Basadrito para Windows", MB_OK | MB_ICONERROR);
    }
    return 1;
}
